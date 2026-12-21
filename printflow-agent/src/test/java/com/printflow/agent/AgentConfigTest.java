package com.printflow.agent;

import com.printflow.agent.config.AgentConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentConfigTest {

    @Test
    void loadsDefaultsFromEnvironment() {
        AgentConfig config = AgentConfig.fromEnvironment();
        assertEquals("http://localhost:8080", config.serverBaseUrl());
        assertTrue(config.heartbeatIntervalSeconds() > 0);
        assertTrue(config.pollIntervalSeconds() > 0);
    }
}
