package com.yupi.yuaiagent.travel.model;

import java.util.List;

public record TravelConversationView(
        String id,
        PlanningStage stage,
        TravelRequirement requirement,
        RequirementResult lastResult,
        List<TravelMessage> messages
) {
}
