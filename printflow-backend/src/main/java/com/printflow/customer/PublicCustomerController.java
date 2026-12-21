package com.printflow.customer;

import com.printflow.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/public")
public class PublicCustomerController {

    private final CustomerPortalService portalService;

    public PublicCustomerController(CustomerPortalService portalService) {
        this.portalService = portalService;
    }

    @GetMapping("/qr/{qrToken}")
    public ApiResponse<CustomerPortalService.PublicShopInfo> getShopByQr(@PathVariable String qrToken) {
        return ApiResponse.ok(portalService.getPublicShopInfo(qrToken));
    }

    @PostMapping("/qr/{qrToken}/sessions")
    public ResponseEntity<ApiResponse<CustomerPortalService.SessionDto>> createSession(
            @PathVariable String qrToken,
            @RequestBody(required = false) CustomerPortalService.CreateSessionRequest request,
            HttpServletRequest http) {
        var session = portalService.createSession(
                qrToken, request, http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Customer session created", session));
    }

    @PostMapping(value = "/sessions/{sessionToken}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<List<CustomerPortalService.UploadedFileDto>>> uploadFiles(
            @PathVariable String sessionToken,
            @RequestParam("files") MultipartFile[] files) {
        var uploaded = portalService.uploadFiles(sessionToken, files);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Files uploaded successfully", uploaded));
    }

    @GetMapping("/sessions/{sessionToken}/files")
    public ApiResponse<List<CustomerPortalService.UploadedFileDto>> listFiles(@PathVariable String sessionToken) {
        return ApiResponse.ok(portalService.listSessionFiles(sessionToken));
    }

    @GetMapping("/sessions/{sessionToken}/files/{fileId}/preview")
    public ResponseEntity<byte[]> previewFile(@PathVariable String sessionToken, @PathVariable Long fileId) {
        var binary = portalService.previewFile(sessionToken, fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(binary.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + binary.filename() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(binary.bytes());
    }

    @DeleteMapping("/sessions/{sessionToken}/files/{fileId}")
    public ApiResponse<Void> removeFile(@PathVariable String sessionToken, @PathVariable Long fileId) {
        portalService.removeFile(sessionToken, fileId);
        return ApiResponse.ok("File removed", null);
    }

    @GetMapping("/jobs/{jobCode}/status")
    public ApiResponse<CustomerPortalService.JobStatusDto> jobStatus(
            @PathVariable String jobCode,
            @RequestParam String sessionToken) {
        return ApiResponse.ok(portalService.getJobStatus(jobCode, sessionToken));
    }
}
