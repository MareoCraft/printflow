package com.printflow.agent;

import com.printflow.audit.AuditService;
import com.printflow.auth.PrintFlowPrincipal;
import com.printflow.common.ApiResponse;
import com.printflow.common.ResourceNotFoundException;
import com.printflow.shop.ShopLocation;
import com.printflow.shop.ShopLocationRepository;
import com.printflow.tenant.TenantContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

@RestController
@RequestMapping("/api/v1/shops/me/agents")
public class ShopAgentController {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PrintAgentRepository agentRepository;
    private final ShopLocationRepository locationRepository;
    private final TenantContextResolver tenantResolver;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public ShopAgentController(PrintAgentRepository agentRepository,
                               ShopLocationRepository locationRepository,
                               TenantContextResolver tenantResolver,
                               PasswordEncoder passwordEncoder,
                               AuditService auditService) {
        this.agentRepository = agentRepository;
        this.locationRepository = locationRepository;
        this.tenantResolver = tenantResolver;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public record RegisterAgentRequest(@NotBlank @Size(max = 120) String name) {}

    public record AgentDto(
            Long id,
            String agentCode,
            String name,
            String hostName,
            String osVersion,
            String agentVersion,
            String status,
            Instant lastHeartbeatAt,
            boolean active
    ) {
        public static AgentDto from(PrintAgent a) {
            return new AgentDto(a.getId(), a.getAgentCode(), a.getName(), a.getHostName(),
                    a.getOsVersion(), a.getAgentVersion(), a.getStatus(), a.getLastHeartbeatAt(), a.isActive());
        }
    }

    public record RegisteredAgentResponse(AgentDto agent, String plainApiKeyOnce) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<AgentDto>> list() {
        Long shopId = tenantResolver.requireCurrentShopId();
        return ApiResponse.ok(agentRepository.findByShopIdOrderByIdAsc(shopId).stream()
                .map(AgentDto::from).toList());
    }

    @PostMapping
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ResponseEntity<ApiResponse<RegisteredAgentResponse>> register(
            @Valid @RequestBody RegisterAgentRequest req,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        ShopLocation location = locationRepository.findByShopId(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop location not found"));

        byte[] keyBytes = new byte[32];
        RANDOM.nextBytes(keyBytes);
        String rawApiKey = "pfa_" + Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes);

        PrintAgent agent = new PrintAgent();
        agent.setShopId(shopId);
        agent.setLocationId(location.getId());
        agent.setAgentCode(generateUniqueAgentCode());
        agent.setName(req.name().trim());
        agent.setApiKeyHash(passwordEncoder.encode(rawApiKey));
        agent.setStatus("OFFLINE");
        agent.setActive(true);
        agent = agentRepository.save(agent);

        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINT_AGENT_REGISTERED",
                "PRINT_AGENT", String.valueOf(agent.getId()),
                "{\"agentCode\":\"" + agent.getAgentCode() + "\"}", http.getRemoteAddr());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Print Agent registered. Save the API key now — it will not be shown again.",
                        new RegisteredAgentResponse(AgentDto.from(agent), rawApiKey)));
    }

    @DeleteMapping("/{agentId}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    @Transactional
    public ApiResponse<Void> revoke(
            @PathVariable Long agentId,
            @AuthenticationPrincipal PrintFlowPrincipal principal,
            HttpServletRequest http) {
        Long shopId = tenantResolver.requireCurrentShopId();
        PrintAgent agent = agentRepository.findByIdAndShopId(agentId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Print Agent not found"));
        agent.setActive(false);
        agent.setStatus("OFFLINE");
        agentRepository.save(agent);
        auditService.record(shopId, "SHOP_USER", principal.userId(), "PRINT_AGENT_REVOKED",
                "PRINT_AGENT", String.valueOf(agentId), null, http.getRemoteAddr());
        return ApiResponse.ok("Print Agent revoked", null);
    }

    private String generateUniqueAgentCode() {
        for (int i = 0; i < 20; i++) {
            StringBuilder sb = new StringBuilder("AG-");
            for (int j = 0; j < 6; j++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!agentRepository.existsByAgentCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate unique agent code");
    }
}
