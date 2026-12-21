package com.printflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportsSecurityAndAuditTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "9 Audit St", "city", "Delhi",
                "state", "Delhi", "country", "India",
                "password", "SecurePass1!", "confirmPassword", "SecurePass1!"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    @Test
    void auditIsolationReportsNotificationsAndSecurityHeaders() throws Exception {
        JsonNode shopA = registerShop("Audit Shop A", "audita@test.printflow");
        long shopAId = shopA.path("shopId").asLong();
        String tokenA = shopA.path("auth").path("accessToken").asText();

        JsonNode shopB = registerShop("Audit Shop B", "auditb@test.printflow");
        long shopBId = shopB.path("shopId").asLong();
        String tokenB = shopB.path("auth").path("accessToken").asText();

        // 1. Audit logs are strictly tenant-isolated
        MvcResult auditA = mockMvc.perform(get("/api/v1/shops/me/audit-logs")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andReturn();
        for (JsonNode row : objectMapper.readTree(auditA.getResponse().getContentAsString())
                .path("data").path("content")) {
            assertThat(row.path("shopId").asLong()).isEqualTo(shopAId);
            assertThat(row.path("shopId").asLong()).isNotEqualTo(shopBId);
        }

        // 2. Staff cannot access owner-only audit logs
        mockMvc.perform(post("/api/v1/shops/me/staff")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Audit Staff", "email", "auditstaff@test.printflow",
                                "mobile", "9000000002", "password", "StaffPass1!", "roleCode", "SHOP_STAFF"
                        ))))
                .andExpect(status().isCreated());
        MvcResult staffLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "auditstaff@test.printflow", "password", "StaffPass1!"
                        ))))
                .andExpect(status().isOk()).andReturn();
        String staffToken = objectMapper.readTree(staffLogin.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/shops/me/audit-logs")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // 3. Reports summary & revenue-by-method return real structured metrics
        mockMvc.perform(get("/api/v1/shops/me/reports/summary")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalJobs").value(0));

        mockMvc.perform(get("/api/v1/shops/me/reports/revenue-by-method")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.CASH").value(0))
                .andExpect(jsonPath("$.data.UPI_QR").value(0))
                .andExpect(jsonPath("$.data.ONLINE").value(0));

        // 4. Notifications polling endpoint works
        mockMvc.perform(get("/api/v1/shops/me/notifications")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        // 5. Public frontend pages serve cleanly without auth
        mockMvc.perform(get("/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/public/register.html")).andExpect(status().isOk());
        mockMvc.perform(get("/public/login.html")).andExpect(status().isOk());
        mockMvc.perform(get("/shop-admin/dashboard.html")).andExpect(status().isOk());
        mockMvc.perform(get("/customer/upload.html")).andExpect(status().isOk());
    }
}
