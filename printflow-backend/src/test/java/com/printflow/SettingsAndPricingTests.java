package com.printflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SettingsAndPricingTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "1 Print Ave", "city", "Bengaluru",
                "state", "Karnataka", "country", "India",
                "password", "SecurePass1!", "confirmPassword", "SecurePass1!"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private byte[] createPdf(int pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void settingsPricingEstimateAndValidationFlow() throws Exception {
        JsonNode shopA = registerShop("Price Shop A", "pricea@test.printflow");
        String tokenA = shopA.path("auth").path("accessToken").asText();
        String qrA = shopA.path("qrToken").asText();

        JsonNode shopB = registerShop("Price Shop B", "priceb@test.printflow");
        String tokenB = shopB.path("auth").path("accessToken").asText();

        // 1. Shop A updates general settings (auto print ON, maxUploadMb=10)
        String settingsJson = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("primaryColor", "#198754"),
                Map.entry("brandTagline", "Fast Campus Printing"),
                Map.entry("autoPrintEnabled", true),
                Map.entry("manualApprovalRequired", false),
                Map.entry("queuePaused", false),
                Map.entry("maxRetryAttempts", 3),
                Map.entry("jobExpirationMinutes", 60),
                Map.entry("failedJobPolicy", "HOLD_FOR_REVIEW"),
                Map.entry("fileRetentionHours", 12),
                Map.entry("customerSessionTtlMinutes", 45),
                Map.entry("maxUploadMb", 10),
                Map.entry("allowedFormats", "PDF,JPG,PNG")
        ));
        mockMvc.perform(put("/api/v1/shops/me/settings")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(settingsJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.autoPrintEnabled").value(true))
                .andExpect(jsonPath("$.data.maxRetryAttempts").value(3));

        // 2. Shop A restricts maxCopies = 5
        String printSettingsJson = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("defaultColorMode", "BW"),
                Map.entry("defaultPaperSize", "A4"),
                Map.entry("defaultCopies", 1),
                Map.entry("minCopies", 1),
                Map.entry("maxCopies", 5),
                Map.entry("defaultOrientation", "PORTRAIT"),
                Map.entry("defaultDuplexMode", "SINGLE_SIDED"),
                Map.entry("defaultPrintQuality", "NORMAL"),
                Map.entry("defaultPagesPerSheet", 1),
                Map.entry("defaultCollation", true),
                Map.entry("allowedColorModes", "BW,COLOR"),
                Map.entry("allowedPaperSizes", "A4,A3"),
                Map.entry("allowedOrientations", "PORTRAIT,LANDSCAPE"),
                Map.entry("allowedDuplexModes", "SINGLE_SIDED,DOUBLE_SIDED"),
                Map.entry("allowedQualities", "DRAFT,NORMAL,HIGH"),
                Map.entry("allowedPagesPerSheet", "1,2,4,6,9,16"),
                Map.entry("allowCustomPageRange", true)
        ));
        mockMvc.perform(put("/api/v1/shops/me/print-settings")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(printSettingsJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.maxCopies").value(5));

        // 3. Shop A adds custom A4 Color HIGH pricing rule (15.00/sheet + 5.00 handling)
        String ruleJson = objectMapper.writeValueAsString(Map.of(
                "ruleName", "A4 Color High Quality",
                "colorMode", "COLOR",
                "paperSize", "A4",
                "duplexMode", "SINGLE_SIDED",
                "printQuality", "HIGH",
                "pricePerPage", 15.00,
                "additionalCharge", 5.00,
                "active", true
        ));
        MvcResult ruleRes = mockMvc.perform(post("/api/v1/shops/me/pricing")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(ruleJson))
                .andExpect(status().isCreated())
                .andReturn();
        long ruleId = objectMapper.readTree(ruleRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // CROSS-TENANT: Shop B cannot delete Shop A's pricing rule
        mockMvc.perform(delete("/api/v1/shops/me/pricing/" + ruleId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 4. Customer creates session & uploads 10-page PDF
        MvcResult sRes = mockMvc.perform(post("/api/v1/public/qr/" + qrA + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Kiran\"}"))
                .andExpect(status().isCreated()).andReturn();
        String sessionToken = objectMapper.readTree(sRes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionToken + "/files")
                        .file(new MockMultipartFile("files", "thesis.pdf", "application/pdf", createPdf(10))))
                .andExpect(status().isCreated());

        // 5. Estimate: custom range "1-3,5" (4 pages), pagesPerSheet=2 (2 sheets/copy), copies=3 (6 billable sheets)
        //    6 * 15.00 + 5.00 = 95.00 INR
        String estJson = objectMapper.writeValueAsString(Map.of(
                "colorMode", "COLOR",
                "paperSize", "A4",
                "copies", 3,
                "orientation", "PORTRAIT",
                "duplexMode", "SINGLE_SIDED",
                "pageRangeMode", "CUSTOM",
                "customPageRange", "1-3,5",
                "pagesPerSheet", 2,
                "printQuality", "HIGH",
                "collation", true
        ));
        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON).content(estJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDocumentPages").value(10))
                .andExpect(jsonPath("$.data.selectedPages").value(4))
                .andExpect(jsonPath("$.data.sheetsPerCopy").value(2))
                .andExpect(jsonPath("$.data.totalBillableSheets").value(6))
                .andExpect(jsonPath("$.data.subtotal").value(90.00))
                .andExpect(jsonPath("$.data.additionalCharge").value(5.00))
                .andExpect(jsonPath("$.data.totalAmount").value(95.00));

        // 6. Reject copies exceeding shop maxCopies (5)
        String tooManyCopies = objectMapper.writeValueAsString(Map.of(
                "colorMode", "BW", "paperSize", "A4", "copies", 9,
                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                "printQuality", "NORMAL", "collation", true
        ));
        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON).content(tooManyCopies))
                .andExpect(status().isBadRequest());

        // 7. Reject out-of-bounds page range "1-99"
        String badRange = objectMapper.writeValueAsString(Map.of(
                "colorMode", "BW", "paperSize", "A4", "copies", 1,
                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                "pageRangeMode", "CUSTOM", "customPageRange", "1-99",
                "pagesPerSheet", 1, "printQuality", "NORMAL", "collation", true
        ));
        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON).content(badRange))
                .andExpect(status().isBadRequest());
    }
}
