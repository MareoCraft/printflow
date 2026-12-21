package com.printflow.printer;

import com.printflow.common.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "printers")
public class Printer extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "shop_id", nullable = false)
    private Long shopId;

    @Column(name = "location_id", nullable = false)
    private Long locationId;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "system_name", nullable = false, length = 255)
    private String systemName;

    @Column(name = "connection_type", nullable = false, length = 30)
    private String connectionType = "USB";

    @Column(name = "network_address", length = 255)
    private String networkAddress;

    @Column(name = "ipp_uri", length = 500)
    private String ippUri;

    @Column(name = "driver_name", length = 255)
    private String driverName;

    @Column(name = "supports_color", nullable = false)
    private boolean supportsColor = false;

    @Column(name = "supports_duplex", nullable = false)
    private boolean supportsDuplex = false;

    @Column(name = "supported_paper_sizes", nullable = false, length = 150)
    private String supportedPaperSizes = "A4";

    @Column(name = "supported_qualities", nullable = false, length = 100)
    private String supportedQualities = "NORMAL";

    @Column(name = "capabilities_json", columnDefinition = "TEXT")
    private String capabilitiesJson;

    @Column(nullable = false, length = 30)
    private String status = "UNKNOWN";

    @Column(name = "last_error_message", length = 500)
    private String lastErrorMessage;

    @Column(nullable = false)
    private int priority = 10;

    @Column(name = "is_preferred", nullable = false)
    private boolean preferred = false;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "is_mock", nullable = false)
    private boolean mock = false;

    @Column(name = "last_status_at")
    private Instant lastStatusAt;

    public Long getId() { return id; }
    public Long getShopId() { return shopId; }
    public void setShopId(Long shopId) { this.shopId = shopId; }
    public Long getLocationId() { return locationId; }
    public void setLocationId(Long locationId) { this.locationId = locationId; }
    public Long getAgentId() { return agentId; }
    public void setAgentId(Long agentId) { this.agentId = agentId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSystemName() { return systemName; }
    public void setSystemName(String systemName) { this.systemName = systemName; }
    public String getConnectionType() { return connectionType; }
    public void setConnectionType(String connectionType) { this.connectionType = connectionType; }
    public String getNetworkAddress() { return networkAddress; }
    public void setNetworkAddress(String networkAddress) { this.networkAddress = networkAddress; }
    public String getIppUri() { return ippUri; }
    public void setIppUri(String ippUri) { this.ippUri = ippUri; }
    public String getDriverName() { return driverName; }
    public void setDriverName(String driverName) { this.driverName = driverName; }
    public boolean isSupportsColor() { return supportsColor; }
    public void setSupportsColor(boolean supportsColor) { this.supportsColor = supportsColor; }
    public boolean isSupportsDuplex() { return supportsDuplex; }
    public void setSupportsDuplex(boolean supportsDuplex) { this.supportsDuplex = supportsDuplex; }
    public String getSupportedPaperSizes() { return supportedPaperSizes; }
    public void setSupportedPaperSizes(String supportedPaperSizes) { this.supportedPaperSizes = supportedPaperSizes; }
    public String getSupportedQualities() { return supportedQualities; }
    public void setSupportedQualities(String supportedQualities) { this.supportedQualities = supportedQualities; }
    public String getCapabilitiesJson() { return capabilitiesJson; }
    public void setCapabilitiesJson(String capabilitiesJson) { this.capabilitiesJson = capabilitiesJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
    public int getPriority() { return priority; }
    public void setPriority(int priority) { this.priority = priority; }
    public boolean isPreferred() { return preferred; }
    public void setPreferred(boolean preferred) { this.preferred = preferred; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }
    public Instant getLastStatusAt() { return lastStatusAt; }
    public void setLastStatusAt(Instant lastStatusAt) { this.lastStatusAt = lastStatusAt; }
}
