package com.printflow.shop;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "shop_settings")
public class ShopSettings extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false, unique = true)
    private Long shopId;

    @Column(name = "primary_color", length = 20)
    private String primaryColor = "#0d6efd";

    @Column(name = "brand_tagline", length = 255)
    private String brandTagline;

    @Column(name = "auto_print_enabled", nullable = false)
    private boolean autoPrintEnabled = false;

    @Column(name = "manual_approval_required", nullable = false)
    private boolean manualApprovalRequired = true;

    @Column(name = "queue_paused", nullable = false)
    private boolean queuePaused = false;

    @Column(name = "max_retry_attempts", nullable = false)
    private int maxRetryAttempts = 2;

    @Column(name = "job_expiration_minutes", nullable = false)
    private int jobExpirationMinutes = 120;

    @Column(name = "failed_job_policy", nullable = false, length = 40)
    private String failedJobPolicy = "HOLD_FOR_REVIEW";

    @Column(name = "file_retention_hours", nullable = false)
    private int fileRetentionHours = 1;

    @Column(name = "customer_session_ttl_minutes", nullable = false)
    private int customerSessionTtlMinutes = 30;

    @Column(name = "max_upload_mb", nullable = false)
    private int maxUploadMb = 25;

    @Column(name = "allowed_formats", nullable = false, length = 200)
    private String allowedFormats = "PDF,JPG,JPEG,PNG";

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public String getPrimaryColor() { return primaryColor; }
    public void setPrimaryColor(String primaryColor) { this.primaryColor = primaryColor; }
    public String getBrandTagline() { return brandTagline; }
    public void setBrandTagline(String brandTagline) { this.brandTagline = brandTagline; }
    public boolean isAutoPrintEnabled() { return autoPrintEnabled; }
    public void setAutoPrintEnabled(boolean autoPrintEnabled) { this.autoPrintEnabled = autoPrintEnabled; }
    public boolean isManualApprovalRequired() { return manualApprovalRequired; }
    public void setManualApprovalRequired(boolean manualApprovalRequired) { this.manualApprovalRequired = manualApprovalRequired; }
    public boolean isQueuePaused() { return queuePaused; }
    public void setQueuePaused(boolean queuePaused) { this.queuePaused = queuePaused; }
    public int getMaxRetryAttempts() { return maxRetryAttempts; }
    public void setMaxRetryAttempts(int maxRetryAttempts) { this.maxRetryAttempts = maxRetryAttempts; }
    public int getJobExpirationMinutes() { return jobExpirationMinutes; }
    public void setJobExpirationMinutes(int jobExpirationMinutes) { this.jobExpirationMinutes = jobExpirationMinutes; }
    public String getFailedJobPolicy() { return failedJobPolicy; }
    public void setFailedJobPolicy(String failedJobPolicy) { this.failedJobPolicy = failedJobPolicy; }
    public int getFileRetentionHours() { return fileRetentionHours; }
    public void setFileRetentionHours(int fileRetentionHours) { this.fileRetentionHours = fileRetentionHours; }
    public int getCustomerSessionTtlMinutes() { return customerSessionTtlMinutes; }
    public void setCustomerSessionTtlMinutes(int customerSessionTtlMinutes) { this.customerSessionTtlMinutes = customerSessionTtlMinutes; }
    public int getMaxUploadMb() { return maxUploadMb; }
    public void setMaxUploadMb(int maxUploadMb) { this.maxUploadMb = maxUploadMb; }
    public String getAllowedFormats() { return allowedFormats; }
    public void setAllowedFormats(String allowedFormats) { this.allowedFormats = allowedFormats; }
}
