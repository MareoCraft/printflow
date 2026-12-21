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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PrinterAndAgentTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "22 Tech Park", "city", "Hyderabad",
                "state", "Telangana", "country", "India",
                "password", "SecurePass1!", "confirmPassword", "SecurePass1!"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    @Test
    void agentRegistrationHeartbeatSyncAndTenantIsolation() throws Exception {
        JsonNode shopA = registerShop("Agent Shop A", "agenta@test.printflow");
        String tokenA = shopA.path("auth").path("accessToken").asText();

        JsonNode shopB = registerShop("Agent Shop B", "agentb@test.printflow");
        String tokenB = shopB.path("auth").path("accessToken").asText();

        // 1. Shop A registers a Print Agent
        MvcResult regRes = mockMvc.perform(post("/api/v1/shops/me/agents")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Front Desk PC\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.agent.status").value("OFFLINE"))
                .andReturn();
        JsonNode regData = objectMapper.readTree(regRes.getResponse().getContentAsString()).path("data");
        long agentAId = regData.path("agent").path("id").asLong();
        String agentCode = regData.path("agent").path("agentCode").asText();
        String plainApiKey = regData.path("plainApiKeyOnce").asText();
        assertThat(agentCode).startsWith("AG-");
        assertThat(plainApiKey).startsWith("pfa_");

        // 2. Wrong API key rejected with 401
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("X-Agent-Code", agentCode)
                        .header("X-Agent-Api-Key", "pfa_wrong_key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // 3. Valid agent heartbeat flips status to ONLINE
        mockMvc.perform(post("/api/v1/agent/heartbeat")
                        .header("X-Agent-Code", agentCode)
                        .header("X-Agent-Api-Key", plainApiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hostName\":\"SHOP-PC-1\",\"osVersion\":\"Windows 11\",\"agentVersion\":\"0.1.0-SNAPSHOT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ONLINE"));

        // 4. Agent syncs discovered printers (strictly to Shop A)
        String syncBody = objectMapper.writeValueAsString(List.of(Map.of(
                "name", "HP LaserJet Pro",
                "systemName", "HP_LaserJet_Pro_USB",
                "connectionType", "USB",
                "supportsColor", false,
                "supportsDuplex", true,
                "supportedPaperSizes", "A4,A5,LETTER",
                "supportedQualities", "DRAFT,NORMAL,HIGH",
                "status", "IDLE"
        )));
        MvcResult syncRes = mockMvc.perform(post("/api/v1/agent/printers/sync")
                        .header("X-Agent-Code", agentCode)
                        .header("X-Agent-Api-Key", plainApiKey)
                        .contentType(MediaType.APPLICATION_JSON).content(syncBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].status").value("IDLE"))
                .andReturn();
        long printerId = objectMapper.readTree(syncRes.getResponse().getContentAsString())
                .path("data").get(0).path("id").asLong();

        // 5. Shop A sees its synced printer; Shop B CANNOT see or delete it
        mockMvc.perform(get("/api/v1/shops/me/printers/" + printerId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.supportsDuplex").value(true));

        mockMvc.perform(get("/api/v1/shops/me/printers/" + printerId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/shops/me/printers/" + printerId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/shops/me/agents/" + agentAId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
    }
}
