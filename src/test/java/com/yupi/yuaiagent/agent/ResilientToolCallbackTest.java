package com.yupi.yuaiagent.agent;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ResilientToolCallbackTest {

    @Test
    void shouldReturnRecoverableObservationWhenExternalToolThrows() {
        ToolCallback failing = new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                        .name("spring_ai_mcp_client_amap_maps_maps_search_detail")
                        .description("query detail")
                        .inputSchema("{\"type\":\"object\"}")
                        .build();
            }

            @Override
            public String call(String input) {
                throw new IllegalStateException("Cannot read properties of undefined (reading 'id')");
            }
        };

        ResilientToolCallback callback = new ResilientToolCallback(failing);

        assertTrue(callback.call("{}").startsWith("TOOL_CALL_FAILED:"));
        assertTrue(callback.call("{}").contains("Do not retry"));
        assertTrue(callback.getToolDefinition().description().contains("禁止猜测"));
    }
}
