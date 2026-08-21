package com.yupi.yuaiagent.agent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yuaiagent.travel.model.ConversationTurn;
import com.yupi.yuaiagent.travel.model.ConfirmationSummaryContext;
import com.yupi.yuaiagent.travel.model.ConfirmationSummaryResult;
import com.yupi.yuaiagent.travel.model.RequirementAgentContext;
import com.yupi.yuaiagent.travel.model.RequirementTurnResult;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class RequirementAgent {

    private static final String SYSTEM_PROMPT = """
            你是旅迹 AI 的需求智能体，负责理解本轮旅行需求变化，并返回 RequirementTurnResult。
            只提取本轮新增、修改或清除的字段，不得把旧需求复制进 patch，不得猜测用户未提供的信息。

            Patch 规则：
            1. 用户未提到的字段返回 null，表示 KEEP。
            2. 用户给出新值时设置对应字段，表示 SET。
            3. 用户明确取消某字段时把字段枚举加入 clearFields，表示 CLEAR。
            4. preferences 的空数组不表示清空；明确表示“没有偏好”时将 PREFERENCES 加入 clearFields。
            5. 是否生成 PDF 是必问项且默认建议生成。用户说“默认即可、需要、生成、可以”时返回
               generatePdf=true；“不生成PDF、不需要、不要PDF”必须返回 generatePdf=false。
            6. destination 只能是已选定的具体城市或地区；“江南、南方、海边”等放入 destinationHint。
            7. 可以根据最近对话解析“第一个、后者、就它”等指代，但不能虚构条件。

            suggestedReply 使用自然、简短中文：
            - 补充或修改信息时，根据合并后的需求推测下一项最相关的追问，每次最多推进 1～2 组问题。
            - 当 generatePdf 尚未确定时，必须询问“是否需要生成 PDF 版行程单？如无特别说明，我会默认生成”。
            - 用户询问需求相关问题时直接回答，并且不虚构实时价格、天气、路线或营业时间。
            - 无法理解时礼貌要求澄清。
            不输出 Markdown、JSON、字段名清单或内部思维过程。reason 只写简短提取依据。
            """;

    private static final String CONFIRMATION_SUMMARY_PROMPT = """
            你是旅迹 AI 的需求智能体。现在旅行需求已经由 Java 完成合并、标准化和完整性校验，
            请仅根据提供的最终需求快照生成一段自然、简洁的中文确认摘要，并返回 ConfirmationSummaryResult。

            要求：
            1. 必须准确覆盖出发地、目的地、天数、人数、总预算、全部兴趣偏好、行程节奏和是否生成 PDF。
            2. 数字和金额使用输入中的阿拉伯数字，预算表达为本次旅行的总预算，不能改写成每人预算。
            3. 不得补充酒店星级、交通方式、景点、日期等快照中没有的信息。
            4. 结尾明确请用户确认；不要声称已经开始规划、查询或预订。
            5. summary 使用自然段，不输出 Markdown、字段名清单、JSON 或内部思维过程。
            """;

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;

    public RequirementAgent(ChatModel dashscopeChatModel, ObjectMapper objectMapper) {
        this.chatClient = ChatClient.builder(dashscopeChatModel).build();
        this.objectMapper = objectMapper;
    }

    public RequirementTurnResult handle(RequirementAgentContext context) {
        RequirementTurnResult result = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user("编排意图：" + context.intent()
                        + "\n当前需求：" + json(context.currentRequirement())
                        + "\n最近对话：\n" + formatTurns(context.recentTurns())
                        + "\n用户最新消息：" + context.userMessage())
                .call()
                .entity(RequirementTurnResult.class);
        if (result == null) {
            throw new IllegalStateException("需求智能体未返回结果");
        }
        return result;
    }

    public ConfirmationSummaryResult generateConfirmationSummary(ConfirmationSummaryContext context) {
        if (context == null || context.requirement() == null) {
            throw new IllegalArgumentException("确认摘要缺少最终需求快照");
        }
        ConfirmationSummaryResult result = chatClient.prompt()
                .system(CONFIRMATION_SUMMARY_PROMPT)
                .user("最终旅行需求快照：" + json(context.requirement()))
                .call()
                .entity(ConfirmationSummaryResult.class);
        if (result == null || result.summary() == null || result.summary().isBlank()) {
            throw new IllegalStateException("需求智能体未返回确认摘要");
        }
        return result;
    }

    private String json(Object value) {
        if (value == null) return "暂无";
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法序列化需求上下文", e);
        }
    }

    private String formatTurns(List<ConversationTurn> turns) {
        if (turns == null || turns.isEmpty()) return "暂无";
        return turns.stream().map(turn -> turn.role() + "：" + turn.content())
                .collect(Collectors.joining("\n"));
    }
}
