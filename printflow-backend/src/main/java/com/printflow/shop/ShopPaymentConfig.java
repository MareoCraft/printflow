package com.printflow.shop;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "shop_payment_configs")
public class ShopPaymentConfig extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false, unique = true)
    private Long shopId;

    @Column(name = "payment_mode", nullable = false, length = 40)
    private String paymentMode = "DISABLED";

    @Column(name = "cash_enabled", nullable = false)
    private boolean cashEnabled = false;

    @Column(name = "upi_qr_enabled", nullable = false)
    private boolean upiQrEnabled = false;

    @Column(name = "upi_id", length = 120)
    private String upiId;

    @Column(name = "upi_display_name", length = 150)
    private String upiDisplayName;

    @Column(name = "online_enabled", nullable = false)
    private boolean onlineEnabled = false;

    @Column(name = "gateway_provider", length = 50)
    private String gatewayProvider;

    @Column(name = "gateway_key_id", length = 255)
    private String gatewayKeyId;

    @Column(name = "gateway_secret_encrypted", length = 500)
    private String gatewaySecretEncrypted;

    @Column(name = "webhook_secret_encrypted", length = 500)
    private String webhookSecretEncrypted;

    @Column(name = "require_payment_before_print", nullable = false)
    private boolean requirePaymentBeforePrint = false;

    @Column(nullable = false, length = 10)
    private String currency = "INR";

    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }
    public boolean isCashEnabled() { return cashEnabled; }
    public void setCashEnabled(boolean cashEnabled) { this.cashEnabled = cashEnabled; }
    public boolean isUpiQrEnabled() { return upiQrEnabled; }
    public void setUpiQrEnabled(boolean upiQrEnabled) { this.upiQrEnabled = upiQrEnabled; }
    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }
    public String getUpiDisplayName() { return upiDisplayName; }
    public void setUpiDisplayName(String upiDisplayName) { this.upiDisplayName = upiDisplayName; }
    public boolean isOnlineEnabled() { return onlineEnabled; }
    public void setOnlineEnabled(boolean onlineEnabled) { this.onlineEnabled = onlineEnabled; }
    public String getGatewayProvider() { return gatewayProvider; }
    public void setGatewayProvider(String gatewayProvider) { this.gatewayProvider = gatewayProvider; }
    public String getGatewayKeyId() { return gatewayKeyId; }
    public void setGatewayKeyId(String gatewayKeyId) { this.gatewayKeyId = gatewayKeyId; }
    public String getGatewaySecretEncrypted() { return gatewaySecretEncrypted; }
    public void setGatewaySecretEncrypted(String gatewaySecretEncrypted) { this.gatewaySecretEncrypted = gatewaySecretEncrypted; }
    public String getWebhookSecretEncrypted() { return webhookSecretEncrypted; }
    public void setWebhookSecretEncrypted(String webhookSecretEncrypted) { this.webhookSecretEncrypted = webhookSecretEncrypted; }
    public boolean isRequirePaymentBeforePrint() { return requirePaymentBeforePrint; }
    public void setRequirePaymentBeforePrint(boolean requirePaymentBeforePrint) { this.requirePaymentBeforePrint = requirePaymentBeforePrint; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
