package com.yupi.yuaiagent.travel.model;

public record OrchestrationDecision(
        UserIntent intent,
        AgentRoute route,
        boolean hasRequirementChange,
        double confidence,
        String reason
) {
    public boolean valid() {
        return intent != null && route != null && confidence >= 0 && confidence <= 1;
    }

    public static OrchestrationDecision safeFallback(String reason) {
        return new OrchestrationDecision(
                UserIntent.UNCLEAR, AgentRoute.REQUIREMENT_AGENT, false, 0, reason);
    }
}
