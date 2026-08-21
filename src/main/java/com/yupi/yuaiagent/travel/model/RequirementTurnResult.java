package com.yupi.yuaiagent.travel.model;

public record RequirementTurnResult(
        RequirementPatch patch,
        String suggestedReply,
        boolean understood,
        String reason
) {
    public RequirementTurnResult {
        patch = patch == null ? RequirementPatch.empty() : patch;
    }
}
