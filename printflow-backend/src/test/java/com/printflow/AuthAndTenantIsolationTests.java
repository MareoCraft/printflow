package com.printflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.printflow.platform.PlatformAdmin;
import com.printflow.platform.PlatformAdminRepository;
import com.printflow.pricing.PriceRuleRepository;
import com.printflow.shop.ShopLocationRepository;
import com.printflow.shop.ShopPaymentConfigRepository;
import com.printflow.shop.ShopPrintSettingsRepository;
import com.printflow.shop.ShopSettingsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndTenantIsolationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ShopLocationRepository locationRepository;
    @Autowired private ShopSettingsRepository settingsRepository;
    @Autowired private ShopPrintSettingsRepository printSettingsRepository;
    @Autowired private ShopPaymentConfigRepository paymentConfigRepository;
    @Autowired private PriceRuleRepository priceRuleRepository;
    @Autowired private PlatformAdminRepository platformAdminRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private JsonNode registerShop(String name, String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name,
                "ownerName", name + " Owner",
                "email", email,
                "mobile", "9876543210",
                "address", "123 Main Street",
                "city", "Mumbai",
                "state", "Maharashtra",
                "country", "India",
                "password", password,
                "confirmPassword", password
        ));
        MvcResult result = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    @Test
    void fullMultiTenantAuthRbacAndPlatformFlow() throws Exception {
        // 1. Register Shop A and verify all defaults were created atomically
        JsonNode shopA = registerShop("Alpha Prints", "alpha@test.printflow", "StrongPass1!");
        long shopAId = shopA.path("shopId").asLong();
        String shopAToken = shopA.path("auth").path("accessToken").asText();

        assertThat(shopA.path("shopCode").asText()).startsWith("PF-");
        assertThat(shopA.path("qrToken").asText()).startsWith("QR-");
        assertThat(locationRepository.findByShopId(shopAId)).isPresent();
        assertThat(settingsRepository.findByShopId(shopAId)).isPresent();
        assertThat(printSettingsRepository.findByShopId(shopAId)).isPresent();
        assertThat(paymentConfigRepository.findByShopId(shopAId)).isPresent();
        assertThat(priceRuleRepository.findByShopId(shopAId)).hasSize(12);

        // 2. Duplicate email must fail with 409
        String dupBody = objectMapper.writeValueAsString(Map.of(
                "shopName", "Dup Shop", "ownerName", "Dup", "email", "alpha@test.printflow",
                "mobile", "9999999999", "address", "Addr", "city", "City",
                "state", "State", "country", "India",
                "password", "StrongPass1!", "confirmPassword", "StrongPass1!"
        ));
        mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(dupBody))
                .andExpect(status().isConflict());

        // 3. Password mismatch must fail with 400
        String mismatchBody = objectMapper.writeValueAsString(Map.of(
                "shopName", "Bad Shop", "ownerName", "Bad", "email", "bad@test.printflow",
                "mobile", "9999999999", "address", "Addr", "city", "City",
                "state", "State", "country", "India",
                "password", "StrongPass1!", "confirmPassword", "Different1!"
        ));
        mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(mismatchBody))
                .andExpect(status().isBadRequest());

        // 4. Register Shop B
        JsonNode shopB = registerShop("Beta Prints", "beta@test.printflow", "StrongPass2!");
        long shopBId = shopB.path("shopId").asLong();
        String shopBToken = shopB.path("auth").path("accessToken").asText();
        assertThat(shopBId).isNotEqualTo(shopAId);

        // 5. Shop A creates a staff user
        String staffBody = objectMapper.writeValueAsString(Map.of(
                "fullName", "Alice Staff",
                "email", "alice.staff@alpha.printflow",
                "mobile", "9111111111",
                "password", "StaffPass1!",
                "roleCode", "SHOP_STAFF"
        ));
        MvcResult staffRes = mockMvc.perform(post("/api/v1/shops/me/staff")
                        .header("Authorization", "Bearer " + shopAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffBody))
                .andExpect(status().isCreated())
                .andReturn();
        long aliceId = objectMapper.readTree(staffRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 6. CROSS-TENANT TEST: Shop B MUST NOT see Shop A's staff member
        mockMvc.perform(get("/api/v1/shops/me/staff/" + aliceId)
                        .header("Authorization", "Bearer " + shopBToken))
                .andExpect(status().isNotFound());

        // 7. CROSS-TENANT TEST: Spoofed X-Shop-Id header MUST be ignored
        mockMvc.perform(get("/api/v1/shops/me")
                        .header("Authorization", "Bearer " + shopBToken)
                        .header("X-Shop-Id", String.valueOf(shopAId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(shopBId));

        // 8. Shop Staff logs in and cannot access owner-only or platform-admin endpoints
        String staffLogin = objectMapper.writeValueAsString(Map.of(
                "email", "alice.staff@alpha.printflow", "password", "StaffPass1!"));
        MvcResult staffLoginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(staffLogin))
                .andExpect(status().isOk())
                .andReturn();
        String staffToken = objectMapper.readTree(staffLoginRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/shops/me/staff")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/platform/shops")
                        .header("Authorization", "Bearer " + shopAToken))
                .andExpect(status().isForbidden());

        // 9. Wrong password rejected
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "beta@test.printflow", "password", "WrongPass!"))))
                .andExpect(status().isUnauthorized());

        // 10. Platform Super Admin suspends and reactivates Shop B
        PlatformAdmin admin = new PlatformAdmin();
        admin.setEmail("superadmin@test.printflow");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass1!"));
        admin.setFullName("Test Super Admin");
        admin.setRoleLevel("SUPER_ADMIN");
        admin.setActive(true);
        platformAdminRepository.save(admin);

        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/platform/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "superadmin@test.printflow", "password", "AdminPass1!"))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(post("/api/v1/platform/shops/" + shopBId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        // Suspended shop cannot log in
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "beta@test.printflow", "password", "StrongPass2!"))))
                .andExpect(status().isUnauthorized());

        // Reactivate Shop B -> login succeeds again
        mockMvc.perform(post("/api/v1/platform/shops/" + shopBId + "/reactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "beta@test.printflow", "password", "StrongPass2!"))))
                .andExpect(status().isOk());

        // Stats and audit logs return real persisted data
        mockMvc.perform(get("/api/v1/platform/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalShops").value(2))
                .andExpect(jsonPath("$.data.activeShops").value(2));

        mockMvc.perform(get("/api/v1/platform/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").isNumber());
    }
}
