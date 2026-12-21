package com.printflow.file;

import com.printflow.common.ResourceNotFoundException;
import com.printflow.queue.PrintJobFile;
import com.printflow.queue.PrintJobFileRepository;
import com.printflow.tenant.TenantContextResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated, strictly tenant-scoped file download endpoint for shop owners/staff.
 */
@RestController
@RequestMapping("/api/v1/shops/me/files")
public class ShopFileController {

    private final PrintJobFileRepository fileRepository;
    private final FileStorageService storageService;
    private final TenantContextResolver tenantResolver;

    public ShopFileController(PrintJobFileRepository fileRepository,
                              FileStorageService storageService,
                              TenantContextResolver tenantResolver) {
        this.fileRepository = fileRepository;
        this.storageService = storageService;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long fileId) {
        Long shopId = tenantResolver.requireCurrentShopId();
        PrintJobFile file = fileRepository.findByIdAndShopIdAndDeletedAtIsNull(fileId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        byte[] content = storageService.read(file.getStorageKey());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getMimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getOriginalFilename() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(content);
    }
}
