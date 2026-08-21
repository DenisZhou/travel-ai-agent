package com.yupi.yuaiagent.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * 将外部工具异常转换为 ReAct 可观察的失败结果，让模型选择替代工具继续执行。
 */
@Slf4j
final class ResilientToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final ToolDefinition definition;

    ResilientToolCallback(ToolCallback delegate) {
        this.delegate = delegate;
        ToolDefinition source = delegate.getToolDefinition();
        String description = source.description();
        if (source.name().contains("maps_search_detail")) {
            description += "。id 必须逐字取自之前 maps_text_search 返回的真实 POI id；禁止猜测或编造 id。";
        }
        this.definition = ToolDefinition.builder()
                .name(source.name())
                .description(description)
                .inputSchema(source.inputSchema())
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        try {
            return delegate.call(toolInput);
        } catch (Exception error) {
            return recoverableFailure(error);
        }
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        try {
            return delegate.call(toolInput, toolContext);
        } catch (Exception error) {
            return recoverableFailure(error);
        }
    }

    private String recoverableFailure(Exception error) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        message = message.replaceAll("[\\r\\n]+", " ");
        log.warn("External tool {} failed recoverably: {}", definition.name(), message);
        return "TOOL_CALL_FAILED: " + message
                + ". Do not retry the same call with the same arguments. "
                + "Use a text search to obtain a real POI id, choose another tool, or continue without this non-critical detail.";
    }
}
