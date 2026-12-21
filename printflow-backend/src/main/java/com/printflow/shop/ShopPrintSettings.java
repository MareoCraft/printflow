package com.printflow.shop;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "shop_print_settings")
public class ShopPrintSettings extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false, unique = true)
    private Long shopId;

    @Column(name = "default_color_mode", nullable = false, length = 20)
    private String defaultColorMode = "BW";

    @Column(name = "default_paper_size", nullable = false, length = 20)
    private String defaultPaperSize = "A4";

    @Column(name = "default_copies", nullable = false)
    private int defaultCopies = 1;

    @Column(name = "min_copies", nullable = false)
    private int minCopies = 1;

    @Column(name = "max_copies", nullable = false)
    private int maxCopies = 50;

    @Column(name = "default_orientation", nullable = false, length = 20)
    private String defaultOrientation = "PORTRAIT";

    @Column(name = "default_duplex_mode", nullable = false, length = 20)
    private String defaultDuplexMode = "SINGLE_SIDED";

    @Column(name = "default_print_quality", nullable = false, length = 20)
    private String defaultPrintQuality = "NORMAL";

    @Column(name = "default_pages_per_sheet", nullable = false)
    private int defaultPagesPerSheet = 1;

    @Column(name = "default_collation", nullable = false)
    private boolean defaultCollation = true;

    @Column(name = "allowed_color_modes", nullable = false, length = 60)
    private String allowedColorModes = "BW,COLOR";

    @Column(name = "allowed_paper_sizes", nullable = false, length = 100)
    private String allowedPaperSizes = "A4,A3,A5,LETTER,LEGAL";

    @Column(name = "allowed_orientations", nullable = false, length = 60)
    private String allowedOrientations = "PORTRAIT,LANDSCAPE";

    @Column(name = "allowed_duplex_modes", nullable = false, length = 60)
    private String allowedDuplexModes = "SINGLE_SIDED,DOUBLE_SIDED";

    @Column(name = "allowed_qualities", nullable = false, length = 60)
    private String allowedQualities = "DRAFT,NORMAL,HIGH";

    @Column(name = "allowed_pages_per_sheet", nullable = false, length = 60)
    private String allowedPagesPerSheet = "1,2,4,6,9,16";

    @Column(name = "allow_custom_page_range", nullable = false)
    private boolean allowCustomPageRange = true;

    @Column(name = "customer_visible_options_json", columnDefinition = "TEXT")
    private String customerVisibleOptionsJson;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public String getDefaultColorMode() { return defaultColorMode; }
    public void setDefaultColorMode(String defaultColorMode) { this.defaultColorMode = defaultColorMode; }
    public String getDefaultPaperSize() { return defaultPaperSize; }
    public void setDefaultPaperSize(String defaultPaperSize) { this.defaultPaperSize = defaultPaperSize; }
    public int getDefaultCopies() { return defaultCopies; }
    public void setDefaultCopies(int defaultCopies) { this.defaultCopies = defaultCopies; }
    public int getMinCopies() { return minCopies; }
    public void setMinCopies(int minCopies) { this.minCopies = minCopies; }
    public int getMaxCopies() { return maxCopies; }
    public void setMaxCopies(int maxCopies) { this.maxCopies = maxCopies; }
    public String getDefaultOrientation() { return defaultOrientation; }
    public void setDefaultOrientation(String defaultOrientation) { this.defaultOrientation = defaultOrientation; }
    public String getDefaultDuplexMode() { return defaultDuplexMode; }
    public void setDefaultDuplexMode(String defaultDuplexMode) { this.defaultDuplexMode = defaultDuplexMode; }
    public String getDefaultPrintQuality() { return defaultPrintQuality; }
    public void setDefaultPrintQuality(String defaultPrintQuality) { this.defaultPrintQuality = defaultPrintQuality; }
    public int getDefaultPagesPerSheet() { return defaultPagesPerSheet; }
    public void setDefaultPagesPerSheet(int defaultPagesPerSheet) { this.defaultPagesPerSheet = defaultPagesPerSheet; }
    public boolean isDefaultCollation() { return defaultCollation; }
    public void setDefaultCollation(boolean defaultCollation) { this.defaultCollation = defaultCollation; }
    public String getAllowedColorModes() { return allowedColorModes; }
    public void setAllowedColorModes(String allowedColorModes) { this.allowedColorModes = allowedColorModes; }
    public String getAllowedPaperSizes() { return allowedPaperSizes; }
    public void setAllowedPaperSizes(String allowedPaperSizes) { this.allowedPaperSizes = allowedPaperSizes; }
    public String getAllowedOrientations() { return allowedOrientations; }
    public void setAllowedOrientations(String allowedOrientations) { this.allowedOrientations = allowedOrientations; }
    public String getAllowedDuplexModes() { return allowedDuplexModes; }
    public void setAllowedDuplexModes(String allowedDuplexModes) { this.allowedDuplexModes = allowedDuplexModes; }
    public String getAllowedQualities() { return allowedQualities; }
    public void setAllowedQualities(String allowedQualities) { this.allowedQualities = allowedQualities; }
    public String getAllowedPagesPerSheet() { return allowedPagesPerSheet; }
    public void setAllowedPagesPerSheet(String allowedPagesPerSheet) { this.allowedPagesPerSheet = allowedPagesPerSheet; }
    public boolean isAllowCustomPageRange() { return allowCustomPageRange; }
    public void setAllowCustomPageRange(boolean allowCustomPageRange) { this.allowCustomPageRange = allowCustomPageRange; }
    public String getCustomerVisibleOptionsJson() { return customerVisibleOptionsJson; }
    public void setCustomerVisibleOptionsJson(String customerVisibleOptionsJson) { this.customerVisibleOptionsJson = customerVisibleOptionsJson; }
}
