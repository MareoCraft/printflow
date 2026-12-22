package com.printflow.file;

import com.printflow.queue.PrintJobFile;
import com.printflow.queue.PrintJobFileRepository;
import com.printflow.shop.ShopSettings;
import com.printflow.shop.ShopSettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class FileRetentionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(FileRetentionCleanupService.class);

    private final PrintJobFileRepository fileRepository;
    private final ShopSettingsRepository settingsRepository;
    private final FileStorageService storageService;

    public FileRetentionCleanupService(PrintJobFileRepository fileRepository,
                                       ShopSettingsRepository settingsRepository,
                                       FileStorageService storageService) {
        this.fileRepository = fileRepository;
        this.settingsRepository = settingsRepository;
        this.storageService = storageService;
    }

    @Scheduled(fixedDelayString = "${printflow.storage.cleanup-interval-ms:300000}")
    @Transactional
    public int purgeExpiredFiles() {
        Instant now = Instant.now();
        List<PrintJobFile> activeFiles = fileRepository.findByDeletedAtIsNull();
        if (activeFiles.isEmpty()) {
            return 0;
        }
        // Cache retention hours per shop to avoid N+1 database queries
        java.util.Map<Long, Integer> retentionCache = new java.util.HashMap<>();
        int purged = 0;
        for (PrintJobFile file : activeFiles) {
            int retentionHours = retentionCache.computeIfAbsent(
                    file.getShopId(),
                    sid -> settingsRepository.findByShopId(sid)
                            .map(ShopSettings::getFileRetentionHours)
                            .orElse(1)
            );
            if (file.getCreatedAt().plus(Duration.ofHours(retentionHours)).isBefore(now)) {
                storageService.deleteQuietly(file.getStorageKey());
                file.setDeletedAt(now);
                fileRepository.save(file);
                purged++;
            }
        }
        if (purged > 0) {
            log.info("Purged {} expired customer document(s) per shop retention policies", purged);
        }
        return purged;
    }
}
