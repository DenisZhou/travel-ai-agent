package com.yupi.yuaiagent.travel.model;

import java.time.OffsetDateTime;

public record TravelConversation(
        String id,
        PlanningStage stage,
        TravelRequirement requirement,
        RequirementResult lastResult,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
