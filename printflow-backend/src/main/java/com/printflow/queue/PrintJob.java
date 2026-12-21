package com.printflow.queue;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "print_jobs")
public class PrintJob extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Column(name = "location_id", nullable = false)
    private Long locationId;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "qr_session_id")
    private Long qrSessionId;

    @Column(name = "assigned_printer_id")
    private Long assignedPrinterId;

    @Column(name = "approved_by_user_id")
    private Long approvedByUserId;

    @Column(name = "job_code", nullable = false, unique = true, length = 40)
    private String jobCode;

    @Column(nullable = false, length = 40)
    private String status = "UPLOADED";

    @Column(name = "payment_status", nullable = false, length = 30)
    private String paymentStatus = "NOT_REQUIRED";

    @Column(name = "total_pages", nullable = false)
    private int totalPages = 0;

    @Column(name = "estimated_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal estimatedAmount = BigDecimal.ZERO;

    @Column(name = "final_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal finalAmount = BigDecimal.ZERO;

    @Column(name = "price_breakdown_json", columnDefinition = "TEXT")
    private String priceBreakdownJson;

    @Column(name = "customer_note", length = 500)
    private String customerNote;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "auto_print_snapshot", nullable = false)
    private boolean autoPrintSnapshot = false;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public Long getLocationId() { return locationId; }
    public void setLocationId(Long locationId) { this.locationId = locationId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public Long getQrSessionId() { return qrSessionId; }
    public void setQrSessionId(Long qrSessionId) { this.qrSessionId = qrSessionId; }
    public Long getAssignedPrinterId() { return assignedPrinterId; }
    public void setAssignedPrinterId(Long assignedPrinterId) { this.assignedPrinterId = assignedPrinterId; }
    public Long getApprovedByUserId() { return approvedByUserId; }
    public void setApprovedByUserId(Long approvedByUserId) { this.approvedByUserId = approvedByUserId; }
    public String getJobCode() { return jobCode; }
    public void setJobCode(String jobCode) { this.jobCode = jobCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }
    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }
    public BigDecimal getEstimatedAmount() { return estimatedAmount; }
    public void setEstimatedAmount(BigDecimal estimatedAmount) { this.estimatedAmount = estimatedAmount; }
    public BigDecimal getFinalAmount() { return finalAmount; }
    public void setFinalAmount(BigDecimal finalAmount) { this.finalAmount = finalAmount; }
    public String getPriceBreakdownJson() { return priceBreakdownJson; }
    public void setPriceBreakdownJson(String priceBreakdownJson) { this.priceBreakdownJson = priceBreakdownJson; }
    public String getCustomerNote() { return customerNote; }
    public void setCustomerNote(String customerNote) { this.customerNote = customerNote; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public boolean isAutoPrintSnapshot() { return autoPrintSnapshot; }
    public void setAutoPrintSnapshot(boolean autoPrintSnapshot) { this.autoPrintSnapshot = autoPrintSnapshot; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
