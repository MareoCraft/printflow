package com.printflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.printflow.payment.HmacGatewayPaymentProvider;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentFlowTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "8 Pay Rd", "city", "Kochi",
                "state", "Kerala", "country", "India",
                "password", "SecurePass1!", "confirmPassword", "SecurePass1!"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private byte[] createPdf(int pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    private String submitAwaitingPaymentJob(String qrToken) throws Exception {
        MvcResult sRes = mockMvc.perform(post("/api/v1/public/qr/" + qrToken + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"PayUser\"}"))
                .andExpect(status().isCreated()).andReturn();
        String sessionToken = objectMapper.readTree(sRes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionToken + "/files")
                        .file(new MockMultipartFile("files", "bill.pdf", "application/pdf", createPdf(3))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "BW", "paperSize", "A4", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                                "printQuality", "NORMAL", "collation", true
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/submit")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AWAITING_PAYMENT"));
        return sessionToken;
    }

    @Test
    void cashOnlineSecretSafetyIdempotencyAndTenantIsolation() throws Exception {
        JsonNode shopA = registerShop("Pay Shop A", "paya@test.printflow");
        String tokenA = shopA.path("auth").path("accessToken").asText();
        String qrA = shopA.path("qrToken").asText();

        JsonNode shopB = registerShop("Pay Shop B", "payb@test.printflow");
        String tokenB = shopB.path("auth").path("accessToken").asText();

        String gatewaySecret = "super_secret_gw_key_12345";
        String cfgBody = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("paymentMode", "CASH_AND_ONLINE"),
                Map.entry("cashEnabled", true),
                Map.entry("upiQrEnabled", true),
                Map.entry("upiId", "shopa@upi"),
                Map.entry("upiDisplayName", "Pay Shop A"),
                Map.entry("onlineEnabled", true),
                Map.entry("gatewayProvider", "SANDBOX_HMAC"),
                Map.entry("gatewayKeyId", "pk_test_123"),
                Map.entry("gatewaySecret", gatewaySecret),
                Map.entry("webhookSecret", "whsec_test_999"),
                Map.entry("requirePaymentBeforePrint", true),
                Map.entry("currency", "INR")
        ));
        MvcResult cfgRes = mockMvc.perform(put("/api/v1/shops/me/payment-config")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(cfgBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasGatewaySecret").value(true))
                .andExpect(jsonPath("$.data.hasWebhookSecret").value(true))
                .andReturn();
        // NEVER expose raw secrets in API responses!
        assertThat(cfgRes.getResponse().getContentAsString()).doesNotContain(gatewaySecret);
        assertThat(cfgRes.getResponse().getContentAsString()).doesNotContain("whsec_test_999");

        // 1. Offline CASH collection + idempotency + cross-tenant block
        String sCash = submitAwaitingPaymentJob(qrA);
        assertThat(sCash).isNotBlank();
        MvcResult jobsRes = mockMvc.perform(get("/api/v1/shops/me/jobs")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk()).andReturn();
        long cashJobId = objectMapper.readTree(jobsRes.getResponse().getContentAsString())
                .path("data").get(0).path("id").asLong();

        // Cross-tenant: Shop B cannot collect payment on Shop A's job
        mockMvc.perform(post("/api/v1/shops/me/jobs/" + cashJobId + "/payments/collect")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CASH\",\"idempotencyKey\":\"IDEMP-B-1\"}"))
                .andExpect(status().isNotFound());

        // First cash collection -> PAID, job advances to PENDING_APPROVAL
        MvcResult p1 = mockMvc.perform(post("/api/v1/shops/me/jobs/" + cashJobId + "/payments/collect")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CASH\",\"idempotencyKey\":\"IDEMP-CASH-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andReturn();
        long pay1Id = objectMapper.readTree(p1.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Duplicate idempotency key returns SAME payment row
        mockMvc.perform(post("/api/v1/shops/me/jobs/" + cashJobId + "/payments/collect")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CASH\",\"idempotencyKey\":\"IDEMP-CASH-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(pay1Id));

        // 2. Online payment order + invalid signature rejected + valid HMAC signature advances job
        String sOnline = submitAwaitingPaymentJob(qrA);
        MvcResult ordRes = mockMvc.perform(post("/api/v1/public/sessions/" + sOnline + "/payments/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"IDEMP-ORD-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
        String orderId = objectMapper.readTree(ordRes.getResponse().getContentAsString())
                .path("data").path("providerOrderId").asText();

        // Invalid signature rejected
        mockMvc.perform(post("/api/v1/public/sessions/" + sOnline + "/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderId", orderId, "paymentId", "pay_999", "signature", "bad_sig"))))
                .andExpect(status().isBadRequest());

        // Valid HMAC signature accepted
        String validSig = HmacGatewayPaymentProvider.computeHmac(gatewaySecret, orderId + "|pay_999");
        mockMvc.perform(post("/api/v1/public/sessions/" + sOnline + "/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderId", orderId, "paymentId", "pay_999", "signature", validSig))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.webhookVerified").value(true));
    }
}
