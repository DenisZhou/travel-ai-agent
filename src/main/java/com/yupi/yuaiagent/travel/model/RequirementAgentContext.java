package com.yupi.yuaiagent.travel.model;

import java.util.List;

public record RequirementAgentContext(
        TravelRequirement currentRequirement,
        List<ConversationTurn> recentTurns,
        String userMessage,
        UserIntent intent
) {
}
