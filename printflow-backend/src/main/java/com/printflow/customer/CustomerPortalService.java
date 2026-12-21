package com.printflow.customer;

import com.printflow.common.ResourceNotFoundException;
import com.printflow.file.FileStorageService;
import com.printflow.file.FileValidationService;
import com.printflow.file.MalwareScanner;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintJobFile;
import com.printflow.queue.PrintJobFileRepository;
import com.printflow.queue.PrintJobRepository;
import com.printflow.shop.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class CustomerPortalService {

    private static final String JOB_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ShopRepository shopRepository;
    private final ShopLocationRepository locationRepository;
    private final ShopSettingsRepository settingsRepository;
    private final ShopPrintSettingsRepository printSettingsRepository;
    private final CustomerRepository customerRepository;
    private final QrSessionRepository qrSessionRepository;
    private final PrintJobRepository printJobRepository;
    private final PrintJobFileRepository printJobFileRepository;
    private final FileValidationService validationService;
    private final FileStorageService storageService;
    private final MalwareScanner malwareScanner;

    public CustomerPortalService(ShopRepository shopRepository,
                                 ShopLocationRepository locationRepository,
                                 ShopSettingsRepository settingsRepository,
                                 ShopPrintSettingsRepository printSettingsRepository,
                                 CustomerRepository customerRepository,
                                 QrSessionRepository qrSessionRepository,
                                 PrintJobRepository printJobRepository,
                                 PrintJobFileRepository printJobFileRepository,
                                 FileValidationService validationService,
                                 FileStorageService storageService,
                                 MalwareScanner malwareScanner) {
        this.shopRepository = shopRepository;
        this.locationRepository = locationRepository;
        this.settingsRepository = settingsRepository;
        this.printSettingsRepository = printSettingsRepository;
        this.customerRepository = customerRepository;
        this.qrSessionRepository = qrSessionRepository;
        this.printJobRepository = printJobRepository;
        this.printJobFileRepository = printJobFileRepository;
        this.validationService = validationService;
        this.storageService = storageService;
        this.malwareScanner = malwareScanner;
    }

    public record PublicShopInfo(
            String shopCode,
            String shopName,
            String city,
            String primaryColor,
            String brandTagline,
            int maxUploadMb,
            String allowedFormats,
            String defaultColorMode,
            String defaultPaperSize,
            int minCopies,
            int maxCopies,
            String allowedColorModes,
            String allowedPaperSizes,
            String allowedOrientations,
            String allowedDuplexModes,
            String allowedQualities,
            String allowedPagesPerSheet,
            boolean allowCustomPageRange
    ) {}

    public record CreateSessionRequest(String name, String mobile, String email) {}

    public record SessionDto(String sessionToken, String shopCode, String shopName, Instant expiresAt) {}

    public record UploadedFileDto(
            Long id,
            String jobCode,
            String originalFilename,
            String mimeType,
            long fileSizeBytes,
            String sha256Checksum,
            int pageCount,
            String scanStatus
    ) {
        public static UploadedFileDto from(PrintJobFile f, String jobCode) {
            return new UploadedFileDto(f.getId(), jobCode, f.getOriginalFilename(), f.getMimeType(),
                    f.getFileSizeBytes(), f.getSha256Checksum(), f.getPageCount(), f.getScanStatus());
        }
    }

    public record FileBinary(String filename, String mimeType, byte[] bytes) {}

    public record JobStatusDto(String jobCode, String status, String paymentStatus, int totalPages, Instant updatedAt) {}

    @Transactional(readOnly = true)
    public PublicShopInfo getPublicShopInfo(String qrToken) {
        Shop shop = findActiveShopByQr(qrToken);
        ShopSettings settings = settingsRepository.findByShopId(shop.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));
        ShopPrintSettings ps = printSettingsRepository.findByShopId(shop.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop print settings not found"));
        return new PublicShopInfo(
                shop.getShopCode(), shop.getName(), shop.getCity(),
                settings.getPrimaryColor(), settings.getBrandTagline(),
                settings.getMaxUploadMb(), settings.getAllowedFormats(),
                ps.getDefaultColorMode(), ps.getDefaultPaperSize(),
                ps.getMinCopies(), ps.getMaxCopies(),
                ps.getAllowedColorModes(), ps.getAllowedPaperSizes(),
                ps.getAllowedOrientations(), ps.getAllowedDuplexModes(),
                ps.getAllowedQualities(), ps.getAllowedPagesPerSheet(),
                ps.isAllowCustomPageRange()
        );
    }

    @Transactional
    public SessionDto createSession(String qrToken, CreateSessionRequest req, String ip, String userAgent) {
        Shop shop = findActiveShopByQr(qrToken);
        ShopSettings settings = settingsRepository.findByShopId(shop.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));

        Customer customer = null;
        if (req != null && (hasText(req.name()) || hasText(req.mobile()) || hasText(req.email()))) {
            customer = new Customer();
            customer.setShopId(shop.getId());
            customer.setName(req.name());
            customer.setMobile(req.mobile());
            customer.setEmail(req.email());
            customer = customerRepository.save(customer);
        }

        QrSession session = new QrSession();
        session.setShopId(shop.getId());
        session.setCustomerId(customer != null ? customer.getId() : null);
        session.setSessionToken("QS-" + UUID.randomUUID().toString().replace("-", ""));
        session.setClientIp(ip);
        session.setUserAgent(userAgent != null && userAgent.length() > 500 ? userAgent.substring(0, 500) : userAgent);
        session.setStatus("ACTIVE");
        session.setExpiresAt(Instant.now().plus(Duration.ofMinutes(settings.getCustomerSessionTtlMinutes())));
        session = qrSessionRepository.save(session);

        return new SessionDto(session.getSessionToken(), shop.getShopCode(), shop.getName(), session.getExpiresAt());
    }

    @Transactional
    public List<UploadedFileDto> uploadFiles(String sessionToken, MultipartFile[] files) {
        if (files == null || files.length == 0) {
            throw new IllegalArgumentException("At least one file must be uploaded");
        }
        QrSession session = requireActiveSession(sessionToken);
        ShopSettings settings = settingsRepository.findByShopId(session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Shop settings not found"));

        PrintJob job = getOrCreateDraftJob(session, settings);

        List<UploadedFileDto> uploaded = new ArrayList<>();
        for (MultipartFile mf : files) {
            var validated = validationService.validate(mf, settings.getMaxUploadMb(), settings.getAllowedFormats());
            var scanResult = malwareScanner.scan(validated.content(), validated.sanitizedFilename());
            if (!scanResult.clean()) {
                throw new IllegalArgumentException("File rejected by security scan: " + scanResult.detail());
            }

            var stored = storageService.store(session.getShopId(), job.getId(), validated.extension(), validated.content());

            PrintJobFile entity = new PrintJobFile();
            entity.setShopId(session.getShopId());
            entity.setJobId(job.getId());
            entity.setOriginalFilename(validated.sanitizedFilename());
            entity.setStorageKey(stored.storageKey());
            entity.setMimeType(validated.detectedMimeType());
            entity.setFileSizeBytes(validated.sizeBytes());
            entity.setSha256Checksum(stored.sha256Checksum());
            entity.setPageCount(validated.pageCount());
            entity.setScanStatus(scanResult.status());
            entity = printJobFileRepository.save(entity);

            uploaded.add(UploadedFileDto.from(entity, job.getJobCode()));
        }

        recalculateTotalPages(job);
        return uploaded;
    }

    @Transactional(readOnly = true)
    public List<UploadedFileDto> listSessionFiles(String sessionToken) {
        QrSession session = requireActiveSession(sessionToken);
        return printJobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .map(job -> printJobFileRepository.findByJobIdAndShopIdAndDeletedAtIsNull(job.getId(), session.getShopId())
                        .stream().map(f -> UploadedFileDto.from(f, job.getJobCode())).toList())
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public FileBinary previewFile(String sessionToken, Long fileId) {
        QrSession session = requireActiveSession(sessionToken);
        PrintJob job = printJobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        PrintJobFile file = printJobFileRepository
                .findByIdAndJobIdAndShopIdAndDeletedAtIsNull(fileId, job.getId(), session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        return new FileBinary(file.getOriginalFilename(), file.getMimeType(), storageService.read(file.getStorageKey()));
    }

    @Transactional
    public void removeFile(String sessionToken, Long fileId) {
        QrSession session = requireActiveSession(sessionToken);
        PrintJob job = printJobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
        PrintJobFile file = printJobFileRepository
                .findByIdAndJobIdAndShopIdAndDeletedAtIsNull(fileId, job.getId(), session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));

        storageService.deleteQuietly(file.getStorageKey());
        file.setDeletedAt(Instant.now());
        printJobFileRepository.save(file);
        recalculateTotalPages(job);
    }

    @Transactional(readOnly = true)
    public JobStatusDto getJobStatus(String jobCode, String sessionToken) {
        QrSession session = requireActiveSession(sessionToken);
        PrintJob job = printJobRepository.findByJobCodeAndShopId(jobCode, session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Job not found"));
        if (!session.getId().equals(job.getQrSessionId())) {
            throw new ResourceNotFoundException("Job not found");
        }
        return new JobStatusDto(job.getJobCode(), job.getStatus(), job.getPaymentStatus(),
                job.getTotalPages(), job.getUpdatedAt());
    }

    private PrintJob getOrCreateDraftJob(QrSession session, ShopSettings settings) {
        return printJobRepository.findByQrSessionIdAndStatus(session.getId(), "UPLOADED")
                .orElseGet(() -> {
                    ShopLocation location = locationRepository.findByShopId(session.getShopId())
                            .orElseThrow(() -> new ResourceNotFoundException("Shop location not found"));
                    PrintJob job = new PrintJob();
                    job.setShopId(session.getShopId());
                    job.setLocationId(location.getId());
                    job.setCustomerId(session.getCustomerId());
                    job.setQrSessionId(session.getId());
                    job.setJobCode(generateUniqueJobCode());
                    job.setStatus("UPLOADED");
                    job.setPaymentStatus("NOT_REQUIRED");
                    job.setExpiresAt(Instant.now().plus(Duration.ofMinutes(settings.getJobExpirationMinutes())));
                    return printJobRepository.save(job);
                });
    }

    private void recalculateTotalPages(PrintJob job) {
        int total = printJobFileRepository.findByJobIdAndShopIdAndDeletedAtIsNull(job.getId(), job.getShopId())
                .stream().mapToInt(PrintJobFile::getPageCount).sum();
        job.setTotalPages(total);
        printJobRepository.save(job);
    }

    private Shop findActiveShopByQr(String qrToken) {
        Shop shop = shopRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Shop QR code not found"));
        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new IllegalStateException("This shop is currently unavailable");
        }
        return shop;
    }

    private QrSession requireActiveSession(String sessionToken) {
        QrSession session = qrSessionRepository.findBySessionToken(sessionToken)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        if (!"ACTIVE".equals(session.getStatus()) || session.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalStateException("Customer session has expired");
        }
        return session;
    }

    private String generateUniqueJobCode() {
        for (int i = 0; i < 20; i++) {
            StringBuilder sb = new StringBuilder("JOB-");
            for (int j = 0; j < 8; j++) {
                sb.append(JOB_CHARS.charAt(RANDOM.nextInt(JOB_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!printJobRepository.existsByJobCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate unique job code");
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
