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
import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealWorldPricingTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private byte[] createPdf(int pages) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void allPaperSizesDuplexQualityFallbackCustomRangeAndNullSafety() throws Exception {
        // 1. Register fresh shop
        String regBody = objectMapper.writeValueAsString(Map.of(
                "shopName", "Real Price Shop", "ownerName", "Owner", "email", "realprice@test.printflow",
                "mobile", "9876543210", "address", "1 Main", "city", "Mumbai",
                "state", "MH", "country", "India",
                "password", "StrongPass1!", "confirmPassword", "StrongPass1!"
        ));
        MvcResult regRes = mockMvc.perform(post("/api/v1/public/shops/register")
                        .contentType(MediaType.APPLICATION_JSON).content(regBody))
                .andExpect(status().isCreated()).andReturn();
        String qr = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .path("data").path("qrToken").asText();

        // 2. Customer creates session & uploads 10-page PDF
        MvcResult sRes = mockMvc.perform(post("/api/v1/public/qr/" + qr + "/sessions")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated()).andReturn();
        String session = objectMapper.readTree(sRes.getResponse().getContentAsString())
                .path("data").path("sessionToken").asText();

        mockMvc.perform(multipart("/api/v1/public/sessions/" + session + "/files")
                        .file(new MockMultipartFile("files", "book.pdf", "application/pdf", createPdf(10))))
                .andExpect(status().isCreated());

        // 3. Previously broken: A3 COLOR (10 * 20.00 = 200.00)
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "COLOR", "paperSize", "A3", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                                "printQuality", "NORMAL", "collation", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(200.00));

        // 4. Previously broken: A5 BW DOUBLE_SIDED falls back cleanly to A5 BW rule (10 * 1.50 = 15.00)
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "BW", "paperSize", "A5", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "DOUBLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                                "printQuality", "DRAFT", "collation", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(15.00));

        // 5. Previously broken: LEGAL BW (10 * 3.00 = 30.00)
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "BW", "paperSize", "LEGAL", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 1,
                                "printQuality", "NORMAL", "collation", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(30.00));

        // 6. Custom range with duplicates & spaces: "1, 1, 2-4" = 4 unique pages * 2.00 * 2 copies = 16.00
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "BW", "paperSize", "A4", "copies", 2,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "CUSTOM", "customPageRange", "1, 1, 2-4",
                                "pagesPerSheet", 1, "printQuality", "NORMAL", "collation", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selectedPages").value(4))
                .andExpect(jsonPath("$.data.totalBillableSheets").value(8))
                .andExpect(jsonPath("$.data.totalAmount").value(16.00));

        // 7. 4-up rounding: 10 pages / 4 = ceil(2.5) = 3 sheets * 2.00 = 6.00
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "colorMode", "BW", "paperSize", "A4", "copies", 1,
                                "orientation", "PORTRAIT", "duplexMode", "SINGLE_SIDED",
                                "pageRangeMode", "ALL", "pagesPerSheet", 4,
                                "printQuality", "NORMAL", "collation", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sheetsPerCopy").value(3))
                .andExpect(jsonPath("$.data.totalAmount").value(6.00));

        // 8. Previously threw NPE/500: null pageRangeMode defaults cleanly to ALL
        Map<String, Object> nullRange = new HashMap<>();
        nullRange.put("colorMode", "BW");
        nullRange.put("paperSize", "A4");
        nullRange.put("copies", 1);
        nullRange.put("orientation", "PORTRAIT");
        nullRange.put("duplexMode", "SINGLE_SIDED");
        nullRange.put("pageRangeMode", null);
        nullRange.put("pagesPerSheet", 1);
        nullRange.put("printQuality", "NORMAL");
        nullRange.put("collation", true);
        mockMvc.perform(post("/api/v1/public/sessions/" + session + "/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nullRange)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(20.00));
    }
}
