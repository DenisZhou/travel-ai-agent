package com.yupi.yuaiagent.travel.model;

import java.util.List;

public record RequirementResult(
        TravelRequirement requirement,
        boolean complete,
        List<String> missingFields,
        String reply,
        PlanningStage stage
) {
}
