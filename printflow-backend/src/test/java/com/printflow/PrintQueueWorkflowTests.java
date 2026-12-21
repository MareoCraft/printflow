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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PrintQueueWorkflowTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "5 Queue St", "city", "Chennai",
                "state", "Tamil Nadu", "country", "India",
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

    private JsonNode registerAgent(String token, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/shops/me/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private String uploadEstimateAndGetSession(String qrToken, String colorMode, int pages) throws Exception {
        MvcResult sRes = mockMvc.perform(post("/api/v1/public/qr/" + qrToken + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Customer\"}"))
                .andExpect(status().isCreated()).andReturn();
        String sessionToken = objectMapper.readTree(sRes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionToken + "/files")
                        .file(new MockMultipartFile("files", "doc.pdf", "application/pdf", createPdf(pages))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/public/sessions/" + sessionToken + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", colorMode, "paperSize", "A4", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                                "printQuality", "NORMAL", "collation", true
                        ))))
                .andExpect(status().isOk());
        return sessionToken;
    }

    @Test
    void autoPrintSelectionApprovalRetryUncertainAndAgentIsolation() throws Exception {
        JsonNode shopA = registerShop("Queue Shop A", "queuea@test.printflow");
        String tokenA = shopA.path("auth").path("accessToken").asText();
        String qrA = shopA.path("qrToken").asText();

        JsonNode shopB = registerShop("Queue Shop B", "queueb@test.printflow");
        String tokenB = shopB.path("auth").path("accessToken").asText();

        JsonNode agentA = registerAgent(tokenA, "Shop A Agent");
        String codeA = agentA.path("agent").path("agentCode").asText();
        String keyA = agentA.path("plainApiKeyOnce").asText();

        JsonNode agentB = registerAgent(tokenB, "Shop B Agent");
        String codeB = agentB.path("agent").path("agentCode").asText();
        String keyB = agentB.path("plainApiKeyOnce").asText();

        // Sync two printers on Shop A: BW-only (higher priority 1) and COLOR (lower priority 5)
        String printersJson = objectMapper.writeValueAsString(List.of(
                Map.of("name", "BW Fast", "systemName", "BW_FAST", "connectionType", "USB",
                        "supportsColor", false, "supportsDuplex", true,
                        "supportedPaperSizes", "A4", "supportedQualities", "NORMAL", "status", "IDLE"),
                Map.of("name", "Color Pro", "systemName", "COLOR_PRO", "connectionType", "NETWORK",
                        "supportsColor", true, "supportsDuplex", true,
                        "supportedPaperSizes", "A4", "supportedQualities", "NORMAL", "status", "IDLE")
        ));
        mockMvc.perform(post("/api/v1/agent/printers/sync")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA)
                        .contentType(MediaType.APPLICATION_JSON).content(printersJson))
                .andExpect(status().isOk());

        // 1. AUTO-PRINT OFF (default): submit -> PENDING_APPROVAL -> approve -> agent claim -> PRINTED
        String s1 = uploadEstimateAndGetSession(qrA, "COLOR", 2);
        mockMvc.perform(post("/api/v1/public/sessions/" + s1 + "/submit")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerNote\":\"Urgent\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        MvcResult jobsRes = mockMvc.perform(get("/api/v1/shops/me/jobs")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk()).andReturn();
        long job1Id = objectMapper.readTree(jobsRes.getResponse().getContentAsString())
                .path("data").get(0).path("id").asLong();

        mockMvc.perform(post("/api/v1/shops/me/jobs/" + job1Id + "/approve")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("QUEUED"));

        // Shop B's agent CANNOT claim Shop A's queued job!
        MvcResult bClaim = mockMvc.perform(post("/api/v1/agent/jobs/claim")
                        .header("X-Agent-Code", codeB).header("X-Agent-Api-Key", keyB))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(bClaim.getResponse().getContentAsString()).path("data").isMissingNode()).isTrue();

        // Shop A's agent claims it -> MUST select COLOR_PRO (NOT BW_FAST!)
        MvcResult aClaim = mockMvc.perform(post("/api/v1/agent/jobs/claim")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.printerSystemName").value("COLOR_PRO"))
                .andExpect(jsonPath("$.data.attemptNumber").value(1))
                .andReturn();
        long file1Id = objectMapper.readTree(aClaim.getResponse().getContentAsString())
                .path("data").path("files").get(0).path("fileId").asLong();

        // Agent downloads job file
        mockMvc.perform(get("/api/v1/agent/jobs/" + job1Id + "/files/" + file1Id)
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA))
                .andExpect(status().isOk());

        // Agent reports PRINTED -> COMPLETED
        mockMvc.perform(post("/api/v1/agent/jobs/" + job1Id + "/report")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"PRINTED\",\"spoolerJobId\":\"SPL-101\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // 2. Enable AUTO-PRINT ON -> submit -> immediately QUEUED -> test UNCERTAIN never auto-retries!
        String autoSettings = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("primaryColor", "#0d6efd"), Map.entry("autoPrintEnabled", true),
                Map.entry("manualApprovalRequired", false), Map.entry("queuePaused", false),
                Map.entry("maxRetryAttempts", 2), Map.entry("jobExpirationMinutes", 60),
                Map.entry("failedJobPolicy", "HOLD_FOR_REVIEW"), Map.entry("fileRetentionHours", 24),
                Map.entry("customerSessionTtlMinutes", 30), Map.entry("maxUploadMb", 25),
                Map.entry("allowedFormats", "PDF,JPG,JPEG,PNG")
        ));
        mockMvc.perform(put("/api/v1/shops/me/settings")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(autoSettings))
                .andExpect(status().isOk());

        String s2 = uploadEstimateAndGetSession(qrA, "BW", 1);
        mockMvc.perform(post("/api/v1/public/sessions/" + s2 + "/submit")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("QUEUED"));

        MvcResult c2 = mockMvc.perform(post("/api/v1/agent/jobs/claim")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA))
                .andExpect(status().isOk()).andReturn();
        long job2Id = objectMapper.readTree(c2.getResponse().getContentAsString())
                .path("data").path("jobId").asLong();

        // First report: FAILED_SAFE_TO_RETRY -> re-queued!
        mockMvc.perform(post("/api/v1/agent/jobs/" + job2Id + "/report")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"FAILED_SAFE_TO_RETRY\",\"errorCode\":\"SPOOLER_BUSY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("QUEUED"));

        // Second claim + UNCERTAIN outcome -> MUST move to UNCERTAIN_REVIEW (never auto-requeue!)
        mockMvc.perform(post("/api/v1/agent/jobs/claim")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attemptNumber").value(2));

        mockMvc.perform(post("/api/v1/agent/jobs/" + job2Id + "/report")
                        .header("X-Agent-Code", codeA).header("X-Agent-Api-Key", keyA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"UNCERTAIN\",\"errorMessage\":\"USB disconnected mid-job\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNCERTAIN_REVIEW"));
    }
}
