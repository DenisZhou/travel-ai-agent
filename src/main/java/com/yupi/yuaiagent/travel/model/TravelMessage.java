package com.yupi.yuaiagent.travel.model;

import java.time.OffsetDateTime;

public record TravelMessage(
        long id,
        String conversationId,
        String role,
        String type,
        String content,
        OffsetDateTime createdAt
) {
}
