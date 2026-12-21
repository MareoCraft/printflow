package com.printflow.payment;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.customer.QrSession;
import com.printflow.customer.QrSessionRepository;
import com.printflow.queue.PrintJob;
import com.printflow.queue.PrintJobRepository;
import com.printflow.queue.PrintQueueEngineService;
import com.printflow.shop.Shop;
import com.printflow.shop.ShopPaymentConfig;
import com.printflow.shop.ShopPaymentConfigRepository;
import com.printflow.shop.ShopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private final ShopPaymentConfigRepository configRepository;
    private final PaymentRepository paymentRepository;
    private final PrintJobRepository jobRepository;
    private final ShopRepository shopRepository;
    private final QrSessionRepository qrSessionRepository;
    private final PrintQueueEngineService engineService;
    private final SecretEncryptionService encryptionService;
    private final AuditService auditService;
    private final Map<String, PaymentProvider> providers;

    public PaymentService(ShopPaymentConfigRepository configRepository,
                          PaymentRepository paymentRepository,
                          PrintJobRepository jobRepository,
                          ShopRepository shopRepository,
                          QrSessionRepository qrSessionRepository,
                          PrintQueueEngineService engineService,
                          SecretEncryptionService encryptionService,
                          AuditService auditService,
                          List<PaymentProvider> providerList) {
        this.configRepository = configRepository;
        this.paymentRepository = paymentRepository;
        this.jobRepository = jobRepository;
        this.shopRepository = shopRepository;
        this.qrSessionRepository = qrSessionRepository;
        this.engineService = engineService;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
        this.providers = providerList.stream()
                .collect(Collectors.toMap(PaymentProvider::providerCode, p -> p));
    }

    /** Safe DTO — NEVER exposes raw or encrypted gateway/webhook secrets! */
    public record PaymentConfigDto(
            String paymentMode,
            boolean cashEnabled,
            boolean upiQrEnabled,
            String upiId,
            String upiDisplayName,
            boolean onlineEnabled,
            String gatewayProvider,
            String gatewayKeyId,
            boolean hasGatewaySecret,
            boolean hasWebhookSecret,
            boolean requirePaymentBeforePrint,
            String currency
    ) {
        public static PaymentConfigDto from(ShopPaymentConfig c) {
            return new PaymentConfigDto(
                    c.getPaymentMode(), c.isCashEnabled(), c.isUpiQrEnabled(),
                    c.getUpiId(), c.getUpiDisplayName(), c.isOnlineEnabled(),
                    c.getGatewayProvider(), c.getGatewayKeyId(),
                    c.getGatewaySecretEncrypted() != null && !c.getGatewaySecretEncrypted().isBlank(),
                    c.getWebhookSecretEncrypted() != null && !c.getWebhookSecretEncrypted().isBlank(),
                    c.isRequirePaymentBeforePrint(), c.getCurrency()
            );
        }
    }

    public record UpdatePaymentConfigRequest(
            String paymentMode,
            boolean cashEnabled,
            boolean upiQrEnabled,
            String upiId,
            String upiDisplayName,
            boolean onlineEnabled,
            String gatewayProvider,
            String gatewayKeyId,
            String gatewaySecret,
            String webhookSecret,
            boolean requirePaymentBeforePrint,
            String currency
    ) {}

    public record PublicPaymentOptions(
            String paymentMode,
            boolean cashEnabled,
            boolean upiQrEnabled,
            String upiId,
            String upiDisplayName,
            boolean onlineEnabled,
            boolean requirePaymentBeforePrint,
            String currency
    ) {}

    @Transactional(readOnly = true)
    public PaymentConfigDto getConfig(Long shopId) {
        ShopPaymentConfig cfg = configRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));
        return PaymentConfigDto.from(cfg);
    }

    @Transactional
    public PaymentConfigDto updateConfig(Long shopId, UpdatePaymentConfigRequest req,
                                         PrintFlowPrincipal principal, String ip) {
        ShopPaymentConfig cfg = configRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));
        cfg.setPaymentMode(req.paymentMode().trim().toUpperCase());
        cfg.setCashEnabled(req.cashEnabled());
        cfg.setUpiQrEnabled(req.upiQrEnabled());
        cfg.setUpiId(req.upiId());
        cfg.setUpiDisplayName(req.upiDisplayName());
        cfg.setOnlineEnabled(req.onlineEnabled());
        cfg.setGatewayProvider(req.gatewayProvider() != null ? req.gatewayProvider().trim().toUpperCase() : null);
        cfg.setGatewayKeyId(req.gatewayKeyId());
        if (req.gatewaySecret() != null && !req.gatewaySecret().isBlank()) {
            cfg.setGatewaySecretEncrypted(encryptionService.encrypt(req.gatewaySecret()));
        }
        if (req.webhookSecret() != null && !req.webhookSecret().isBlank()) {
            cfg.setWebhookSecretEncrypted(encryptionService.encrypt(req.webhookSecret()));
        }
        cfg.setRequirePaymentBeforePrint(req.requirePaymentBeforePrint());
        if (req.currency() != null && !req.currency().isBlank()) {
            cfg.setCurrency(req.currency().trim().toUpperCase());
        }
        cfg = configRepository.save(cfg);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PAYMENT_CONFIG_UPDATED",
                "SHOP_PAYMENT_CONFIG", String.valueOf(cfg.getId()), null, ip);
        return PaymentConfigDto.from(cfg);
    }

    @Transactional(readOnly = true)
    public PublicPaymentOptions getPublicOptions(String qrToken) {
        Shop shop = shopRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
        ShopPaymentConfig cfg = configRepository.findByShopId(shop.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));
        return new PublicPaymentOptions(
                cfg.getPaymentMode(), cfg.isCashEnabled(), cfg.isUpiQrEnabled(),
                cfg.isUpiQrEnabled() ? cfg.getUpiId() : null,
                cfg.isUpiQrEnabled() ? cfg.getUpiDisplayName() : null,
                cfg.isOnlineEnabled(), cfg.isRequirePaymentBeforePrint(), cfg.getCurrency()
        );
    }

    @Transactional
    public Payment collectOfflinePayment(Long shopId, Long jobId, String method, String idempotencyKey,
                                         PrintFlowPrincipal principal, String ip) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey.trim());
        if (existing.isPresent()) {
            return existing.get(); // Idempotent: never double-record!
        }

        PrintJob job = jobRepository.findByIdAndShopId(jobId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print job not found"));
        String normalizedMethod = method == null ? "CASH" : method.trim().toUpperCase();
        if (!"CASH".equals(normalizedMethod) && !"UPI_QR".equals(normalizedMethod)) {
            throw new IllegalArgumentException("Offline collection supports CASH or UPI_QR only");
        }

        ShopPaymentConfig cfg = configRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));

        Payment payment = new Payment();
        payment.setShopId(shopId);
        payment.setJobId(job.getId());
        payment.setPaymentMethod(normalizedMethod);
        payment.setProvider("OFFLINE");
        payment.setIdempotencyKey(idempotencyKey.trim());
        payment.setAmount(job.getFinalAmount());
        payment.setCurrency(cfg.getCurrency());
        payment.setStatus("PAID");
        payment.setCollectedByUserId(principal.userId());
        payment.setPaidAt(Instant.now());
        payment = paymentRepository.save(payment);

        job.setPaymentStatus("PAID");
        jobRepository.save(job);

        if ("AWAITING_PAYMENT".equals(job.getStatus())) {
            engineService.advanceAfterPaymentVerified(job);
        }

        auditService.record(shopId, "SHOP_USER", principal.userId(), "PAYMENT_COLLECTED",
                "PAYMENT", String.valueOf(payment.getId()),
                "{\"method\":\"" + normalizedMethod + "\",\"jobId\":" + jobId + "}", ip);
        return payment;
    }

    @Transactional
    public Payment createOnlineOrder(String sessionToken, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey.trim());
        if (existing.isPresent()) {
            return existing.get();
        }
        QrSession session = qrSessionRepository.findBySessionToken(sessionToken)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        PrintJob job = jobRepository.findByQrSessionIdAndStatus(session.getId(), "AWAITING_PAYMENT")
                .orElseThrow(() -> new ResourceNotFoundException("No job awaiting payment for this session"));
        ShopPaymentConfig cfg = configRepository.findByShopId(session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));
        if (!cfg.isOnlineEnabled()) {
            throw new IllegalStateException("Online payment is not enabled for this shop");
        }
        PaymentProvider provider = providers.get(cfg.getGatewayProvider());
        if (provider == null) {
            throw new IllegalStateException("Unsupported payment gateway provider: " + cfg.getGatewayProvider());
        }
        String secret = encryptionService.decrypt(cfg.getGatewaySecretEncrypted());
        var order = provider.createOrder(cfg.getGatewayKeyId(), secret, job.getJobCode(),
                job.getFinalAmount(), cfg.getCurrency());

        Payment payment = new Payment();
        payment.setShopId(session.getShopId());
        payment.setJobId(job.getId());
        payment.setPaymentMethod("ONLINE");
        payment.setProvider(provider.providerCode());
        payment.setProviderOrderId(order.orderId());
        payment.setIdempotencyKey(idempotencyKey.trim());
        payment.setAmount(job.getFinalAmount());
        payment.setCurrency(cfg.getCurrency());
        payment.setStatus("PENDING");
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment verifyOnlinePayment(String sessionToken, String orderId, String paymentId, String signature) {
        QrSession session = qrSessionRepository.findBySessionToken(sessionToken)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        PrintJob job = jobRepository.findByQrSessionIdAndStatus(session.getId(), "AWAITING_PAYMENT")
                .orElseThrow(() -> new ResourceNotFoundException("No job awaiting payment for this session"));
        Payment payment = paymentRepository.findByJobIdAndShopId(job.getId(), session.getShopId()).stream()
                .filter(p -> orderId.equals(p.getProviderOrderId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Payment order not found"));

        if ("PAID".equals(payment.getStatus())) {
            return payment; // Prevent duplicate processing
        }
        ShopPaymentConfig cfg = configRepository.findByShopId(session.getShopId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment config not found"));
        PaymentProvider provider = providers.get(payment.getProvider());
        String secret = encryptionService.decrypt(cfg.getGatewaySecretEncrypted());
        if (provider == null || !provider.verifySignature(secret, orderId, paymentId, signature)) {
            payment.setStatus("FAILED");
            payment.setFailureReason("Invalid payment signature");
            paymentRepository.save(payment);
            throw new IllegalArgumentException("Payment signature verification failed");
        }

        payment.setProviderPaymentId(paymentId);
        payment.setStatus("PAID");
        payment.setWebhookVerified(true);
        payment.setPaidAt(Instant.now());
        payment = paymentRepository.save(payment);

        job.setPaymentStatus("PAID");
        jobRepository.save(job);
        engineService.advanceAfterPaymentVerified(job);
        return payment;
    }
}
