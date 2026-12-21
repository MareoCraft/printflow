package com.printflow.agent;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Authenticates Print Agent requests strictly via X-Agent-Code + X-Agent-Api-Key (BCrypt verified).
 * Guarantees an agent can only ever act within its assigned shopId.
 */
@Service
public class AgentAuthService {

    private final PrintAgentRepository agentRepository;
    private final PasswordEncoder passwordEncoder;

    public AgentAuthService(PrintAgentRepository agentRepository, PasswordEncoder passwordEncoder) {
        this.agentRepository = agentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public PrintAgent authenticate(String agentCode, String apiKey) {
        if (agentCode == null || agentCode.isBlank() || apiKey == null || apiKey.isBlank()) {
            throw new BadCredentialsException("Agent credentials are required");
        }
        PrintAgent agent = agentRepository.findByAgentCodeAndActiveTrue(agentCode.trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid agent credentials"));
        if (!passwordEncoder.matches(apiKey.trim(), agent.getApiKeyHash())) {
            throw new BadCredentialsException("Invalid agent credentials");
        }
        return agent;
    }
}
