package com.printflow.agent.config;

public record AgentConfig(
        String serverBaseUrl,
        String agentCode,
        String apiKey,
        int heartbeatIntervalSeconds,
        int pollIntervalSeconds
) {
    public static final String AGENT_VERSION = "0.1.0-SNAPSHOT";

    public static AgentConfig fromEnvironment() {
        String serverUrl = getEnvOrDefault("PRINTFLOW_SERVER_URL", "http://localhost:8080");
        String code = getEnvOrDefault("PRINTFLOW_AGENT_CODE", "");
        String key = getEnvOrDefault("PRINTFLOW_AGENT_API_KEY", "");
        int heartbeat = parsePositiveInt(getEnvOrDefault("PRINTFLOW_HEARTBEAT_SECONDS", "30"), 30);
        int poll = parsePositiveInt(getEnvOrDefault("PRINTFLOW_POLL_SECONDS", "5"), 5);
        return new AgentConfig(serverUrl, code, key, heartbeat, poll);
    }

    private static String getEnvOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null ? defaultValue : value.trim();
    }

    private static int parsePositiveInt(String raw, int fallback) {
        try {
            int parsed = Integer.parseInt(raw);
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
