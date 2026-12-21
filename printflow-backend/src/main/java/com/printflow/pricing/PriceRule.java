package com.printflow.pricing;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "price_rules")
public class PriceRule extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Column(name = "rule_name", nullable = false, length = 120)
    private String ruleName;

    @Column(name = "color_mode", nullable = false, length = 20)
    private String colorMode = "BW";

    @Column(name = "paper_size", nullable = false, length = 20)
    private String paperSize = "A4";

    @Column(name = "duplex_mode", nullable = false, length = 20)
    private String duplexMode = "SINGLE_SIDED";

    @Column(name = "print_quality", nullable = false, length = 20)
    private String printQuality = "NORMAL";

    @Column(name = "price_per_page", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerPage = BigDecimal.ZERO;

    @Column(name = "additional_charge", nullable = false, precision = 10, scale = 2)
    private BigDecimal additionalCharge = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public String getColorMode() { return colorMode; }
    public void setColorMode(String colorMode) { this.colorMode = colorMode; }
    public String getPaperSize() { return paperSize; }
    public void setPaperSize(String paperSize) { this.paperSize = paperSize; }
    public String getDuplexMode() { return duplexMode; }
    public void setDuplexMode(String duplexMode) { this.duplexMode = duplexMode; }
    public String getPrintQuality() { return printQuality; }
    public void setPrintQuality(String printQuality) { this.printQuality = printQuality; }
    public BigDecimal getPricePerPage() { return pricePerPage; }
    public void setPricePerPage(BigDecimal pricePerPage) { this.pricePerPage = pricePerPage; }
    public BigDecimal getAdditionalCharge() { return additionalCharge; }
    public void setAdditionalCharge(BigDecimal additionalCharge) { this.additionalCharge = additionalCharge; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
