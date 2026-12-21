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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerQrUploadTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private JsonNode registerShop(String name, String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "shopName", name, "ownerName", name + " Owner", "email", email,
                "mobile", "9876543210", "address", "10 Market Rd", "city", "Pune",
                "state", "Maharashtra", "country", "India",
                "password", "SecurePass1!", "confirmPassword", "SecurePass1!"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private byte[] createRealPdf(int pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createRealPng() throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void qrUploadValidationPreviewRemoveAndTenantIsolation() throws Exception {
        // Register Shop A and Shop B
        JsonNode shopA = registerShop("QR Shop A", "qra@test.printflow");
        String qrA = shopA.path("qrToken").asText();
        String tokenA = shopA.path("auth").path("accessToken").asText();

        JsonNode shopB = registerShop("QR Shop B", "qrb@test.printflow");
        String qrB = shopB.path("qrToken").asText();
        String tokenB = shopB.path("auth").path("accessToken").asText();

        // 1. Shop A generates real PNG QR image
        byte[] qrPng = mockMvc.perform(get("/api/v1/shops/me/qr/image?size=256")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(qrPng.length).isGreaterThan(100);
        assertThat(qrPng[0]).isEqualTo((byte) 0x89); // PNG magic byte

        // 2. Customer reads public shop info by QR token
        mockMvc.perform(get("/api/v1/public/qr/" + qrA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shopName").value("QR Shop A"))
                .andExpect(jsonPath("$.data.allowedFormats").value("PDF,JPG,JPEG,PNG"));

        // 3. Customer creates Session A (on Shop A) and Session B (on Shop B)
        MvcResult sARes = mockMvc.perform(post("/api/v1/public/qr/" + qrA + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Priya\",\"mobile\":\"9000000001\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionA = objectMapper.readTree(sARes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        MvcResult sBRes = mockMvc.perform(post("/api/v1/public/qr/" + qrB + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rohan\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessionB = objectMapper.readTree(sBRes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        // 4. Upload real 2-page PDF + real PNG image
        MockMultipartFile pdfFile = new MockMultipartFile(
                "files", "report.pdf", "application/pdf", createRealPdf(2));
        MockMultipartFile pngFile = new MockMultipartFile(
                "files", "photo.png", "image/png", createRealPng());

        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionA + "/files")
                        .file(pdfFile)
                        .file(pngFile))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        JsonNode uploaded = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).path("data");
        long pdfId = uploaded.get(0).path("id").asLong();
        long pngId = uploaded.get(1).path("id").asLong();
        String jobCode = uploaded.get(0).path("jobCode").asText();

        assertThat(uploaded.get(0).path("pageCount").asInt()).isEqualTo(2);
        assertThat(uploaded.get(1).path("pageCount").asInt()).isEqualTo(1);
        assertThat(uploaded.get(0).path("sha256Checksum").asText()).hasSize(64);
        assertThat(uploaded.get(0).path("scanStatus").asText()).isEqualTo("SKIPPED_NO_ENGINE");

        // 5. Reject disguised fake PDF (magic byte validation!)
        MockMultipartFile fakePdf = new MockMultipartFile(
                "files", "malware.pdf", "application/pdf",
                "this is not a real pdf".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionA + "/files")
                        .file(fakePdf))
                .andExpect(status().isBadRequest());

        // 6. Reject disallowed file extension (.exe)
        MockMultipartFile exeFile = new MockMultipartFile(
                "files", "evil.exe", "application/octet-stream", new byte[]{1, 2, 3, 4});
        mockMvc.perform(multipart("/api/v1/public/sessions/" + sessionA + "/files")
                        .file(exeFile))
                .andExpect(status().isBadRequest());

        // 7. Customer preview works for Session A
        mockMvc.perform(get("/api/v1/public/sessions/" + sessionA + "/files/" + pdfId + "/preview"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // 8. CROSS-SESSION: Session B cannot preview or delete Session A's file
        mockMvc.perform(get("/api/v1/public/sessions/" + sessionB + "/files/" + pdfId + "/preview"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/public/sessions/" + sessionB + "/files/" + pdfId))
                .andExpect(status().isNotFound());

        // 9. Shop A can download its file; Shop B CANNOT (cross-tenant protection!)
        mockMvc.perform(get("/api/v1/shops/me/files/" + pdfId + "/download")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mockMvc.perform(get("/api/v1/shops/me/files/" + pdfId + "/download")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 10. Customer tracks job status (3 total pages before removal)
        mockMvc.perform(get("/api/v1/public/jobs/" + jobCode + "/status?sessionToken=" + sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.status").value("UPLOADED"));

        // 11. Remove PNG file before submission -> total pages drops to 2
        mockMvc.perform(delete("/api/v1/public/sessions/" + sessionA + "/files/" + pngId))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/public/jobs/" + jobCode + "/status?sessionToken=" + sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPages").value(2));
    }
}
