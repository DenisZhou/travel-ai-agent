package com.yupi.yuaiagent.travel.model;

import java.util.List;

public record OrchestrationContext(
        PlanningStage stage,
        TravelRequirement currentRequirement,
        List<ConversationTurn> recentTurns,
        String userMessage
) {
}
