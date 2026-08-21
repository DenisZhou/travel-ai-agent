package com.yupi.yuaiagent.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yuaiagent.travel.model.ConversationTurn;
import com.yupi.yuaiagent.travel.model.OrchestrationContext;
import com.yupi.yuaiagent.travel.model.OrchestrationDecision;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.stream.Collectors;

@Component
@Slf4j
public class OrchestratorAgent {

    private static final String SYSTEM_PROMPT = """
            你是旅迹 AI 的编排智能体，只负责识别本轮用户意图并建议路由，不回答用户、不修改数据、不调用工具。
            必须返回 OrchestrationDecision，intent 和 route 必须使用枚举中的精确英文值，confidence 范围为 0 到 1。

            路由规则：
            1. 用户补充旅行信息：PROVIDE_INFORMATION + REQUIREMENT_AGENT。
            2. 用户修改、清除已有条件：MODIFY_REQUIREMENT + REQUIREMENT_AGENT，hasRequirementChange=true。
            3. 用户认可确认摘要且没有任何修改：CONFIRM + PLANNER_AGENT。
            4. 用户询问当前需求、预算范围或确认摘要：ASK_REQUIREMENT_QUESTION + REQUIREMENT_AGENT。
            5. 用户拒绝当前方案但未给出修改：REJECT + WORKFLOW_REPLY。
            6. 用户明确取消本轮收集：CANCEL + WORKFLOW_REPLY。
            7. 无法判断：UNCLEAR + REQUIREMENT_AGENT。

            安全优先级：修改高于确认。类似“可以，但预算改成6000”“好的，不过不要PDF”必须判为 MODIFY_REQUIREMENT。
            “确认一下预算是多少”是提问，不是 CONFIRM。“可以的”“请为我生成”“开始规划”“就按这个方案”且无修改都属于 CONFIRM。
            当前阶段仅作为语义背景；即便你建议 PLANNER_AGENT，Java 工作流仍会校验该迁移是否合法。
            reason 只写简短判定依据，不输出内部思维过程。
            """;

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;

    public OrchestratorAgent(ChatModel dashscopeChatModel, ObjectMapper objectMapper) {
        this.chatClient = ChatClient.builder(dashscopeChatModel).build();
        this.objectMapper = objectMapper;
    }

    public OrchestrationDecision decide(OrchestrationContext context) {
        try {
            OrchestrationDecision decision = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user("当前阶段：" + context.stage()
                            + "\n当前需求：" + json(context.currentRequirement())
                            + "\n最近对话：\n" + formatTurns(context.recentTurns())
                            + "\n用户最新消息：" + context.userMessage())
                    .call()
                    .entity(OrchestrationDecision.class);
            if (decision == null || !decision.valid()) {
                return OrchestrationDecision.safeFallback("编排输出为空或格式无效");
            }
            return decision;
        } catch (RuntimeException error) {
            log.warn("编排智能体输出无法解析，使用安全兜底: {}", error.getMessage());
            return OrchestrationDecision.safeFallback("编排输出无法解析");
        }
    }

    private String json(Object value) {
        if (value == null) return "暂无";
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法序列化编排上下文", e);
        }
    }

    private String formatTurns(List<ConversationTurn> turns) {
        if (turns == null || turns.isEmpty()) return "暂无";
        return turns.stream().map(turn -> turn.role() + "：" + turn.content())
                .collect(Collectors.joining("\n"));
    }
}
