package com.yupi.yuaiagent.travel.model;

public record ConfirmedTravelTask(
        String conversationId,
        TravelRequirement requirement
) {
}
