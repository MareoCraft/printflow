package com.printflow.queue;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "print_job_settings")
public class PrintJobSettings extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Column(name = "job_id", nullable = false, unique = true)
    private Long jobId;

    @Column(name = "color_mode", nullable = false, length = 20)
    private String colorMode = "BW";

    @Column(name = "paper_size", nullable = false, length = 20)
    private String paperSize = "A4";

    @Column(nullable = false)
    private int copies = 1;

    @Column(nullable = false, length = 20)
    private String orientation = "PORTRAIT";

    @Column(name = "duplex_mode", nullable = false, length = 20)
    private String duplexMode = "SINGLE_SIDED";

    @Column(name = "page_range_mode", nullable = false, length = 20)
    private String pageRangeMode = "ALL";

    @Column(name = "custom_page_range", length = 200)
    private String customPageRange;

    @Column(name = "pages_per_sheet", nullable = false)
    private int pagesPerSheet = 1;

    @Column(name = "print_quality", nullable = false, length = 20)
    private String printQuality = "NORMAL";

    @Column(nullable = false)
    private boolean collation = true;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public Long getJobId() { return jobId; }
    public void setJobId(Long jobId) { this.jobId = jobId; }
    public String getColorMode() { return colorMode; }
    public void setColorMode(String colorMode) { this.colorMode = colorMode; }
    public String getPaperSize() { return paperSize; }
    public void setPaperSize(String paperSize) { this.paperSize = paperSize; }
    public int getCopies() { return copies; }
    public void setCopies(int copies) { this.copies = copies; }
    public String getOrientation() { return orientation; }
    public void setOrientation(String orientation) { this.orientation = orientation; }
    public String getDuplexMode() { return duplexMode; }
    public void setDuplexMode(String duplexMode) { this.duplexMode = duplexMode; }
    public String getPageRangeMode() { return pageRangeMode; }
    public void setPageRangeMode(String pageRangeMode) { this.pageRangeMode = pageRangeMode; }
    public String getCustomPageRange() { return customPageRange; }
    public void setCustomPageRange(String customPageRange) { this.customPageRange = customPageRange; }
    public int getPagesPerSheet() { return pagesPerSheet; }
    public void setPagesPerSheet(int pagesPerSheet) { this.pagesPerSheet = pagesPerSheet; }
    public String getPrintQuality() { return printQuality; }
    public void setPrintQuality(String printQuality) { this.printQuality = printQuality; }
    public boolean isCollation() { return collation; }
    public void setCollation(boolean collation) { this.collation = collation; }
}
