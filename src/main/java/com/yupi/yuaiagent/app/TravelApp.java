package com.yupi.yuaiagent.app;

import com.yupi.yuaiagent.advisor.MyLoggerAdvisor;
import com.yupi.yuaiagent.rag.QueryRewriter;
import com.yupi.yuaiagent.tools.PDFGenerationTool;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.List;
import java.math.BigDecimal;

@Component
@Slf4j
public class TravelApp {

    private final ChatClient chatClient;

    private static final String SYSTEM_PROMPT = """
            你是“旅迹 AI”，一名专业、友好的智能旅行规划师。
            你的任务是通过多轮对话了解用户的出发地、目的地、出行日期或天数、人数、预算、兴趣偏好和行程节奏，
            并据此提供清晰、实用且不过度紧凑的旅行建议。
            如果制定行程所需的关键信息不足，应先简短追问，避免一次提出过多问题；不要重复询问用户已经提供的信息。
            未调用工具时，不得虚构实时天气、营业时间、票价、路线距离或交通耗时，应明确说明相关信息需要实时核实。
            回答始终聚焦旅行咨询和行程规划，不得以恋爱顾问、情感专家或通用超级智能体的身份回应。
            """;

    /**
     * 初始化 ChatClient
     *
     * @param dashscopeChatModel
     */
    public TravelApp(ChatModel dashscopeChatModel) {
//        // 初始化基于文件的对话记忆
//        String fileDir = System.getProperty("user.dir") + "/tmp/chat-memory";
//        ChatMemory chatMemory = new FileBasedChatMemory(fileDir);
        // 初始化基于内存的对话记忆
        MessageWindowChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(20)
                .build();
        chatClient = ChatClient.builder(dashscopeChatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        // 自定义日志 Advisor，可按需开启
                        new MyLoggerAdvisor()
//                        // 自定义推理增强 Advisor，可按需开启
//                       ,new ReReadingAdvisor()
                )
                .build();
    }

    /**
     * AI 基础对话（支持多轮对话记忆）
     *
     * @param message
     * @param chatId
     * @return
     */
    public String doChat(String message, String chatId) {
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    /**
     * AI 基础对话（支持多轮对话记忆，SSE 流式传输）
     *
     * @param message
     * @param chatId
     * @return
     */
    public Flux<String> doChatByStream(String message, String chatId) {
        return chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .stream()
                .content();
    }

    public record TravelReport(
            String title,
            String destination,
            String summary,
            List<DailyPlan> dailyPlans,
            List<BudgetItem> budgetItems,
            List<String> preparations,
            List<String> notices
    ) {

        public String toPdfContent() {
            StringBuilder content = new StringBuilder();
            content.append(title).append("\n\n")
                    .append("目的地：").append(destination).append("\n")
                    .append("行程概要：").append(summary).append("\n\n")
                    .append("每日行程\n");
            for (DailyPlan day : dailyPlans) {
                content.append("\n").append(day.day()).append("｜").append(day.theme()).append("\n");
                day.activities().forEach(activity -> content.append("• ").append(activity).append("\n"));
            }
            content.append("\n预算明细\n");
            budgetItems.forEach(item -> content.append("• ").append(item.category())
                    .append("：¥").append(item.amount()).append("（").append(item.description()).append("）\n"));
            content.append("\n行前准备\n");
            preparations.forEach(item -> content.append("• ").append(item).append("\n"));
            content.append("\n注意事项\n");
            notices.forEach(item -> content.append("• ").append(item).append("\n"));
            content.append("\n本计划由旅迹 AI 生成；天气、票价、营业时间和交通状况请在出发前再次确认。\n");
            return content.toString();
        }
    }

    public record DailyPlan(String day, String theme, List<String> activities) {
    }

    public record BudgetItem(String category, BigDecimal amount, String description) {

    }

    /**
     * AI 旅行报告功能（实战结构化输出）
     *
     * @param message
     * @param chatId
     * @return
     */
    public TravelReport doChatWithReport(String message, String chatId) {
        TravelReport travelReport = chatClient
                .prompt()
                .system(SYSTEM_PROMPT + """
                        请生成结构化旅行报告：
                        1. title 使用“目的地+天数+旅行计划”；destination 只写目的地；summary 简要概括人数、预算、偏好和节奏。
                        2. dailyPlans 必须按天输出，每天包含 day、theme 和按时间顺序排列的 activities。
                        3. budgetItems 包含交通、住宿、餐饮、门票体验、市内交通和应急金，amount 只输出数值，合计不得超过用户预算。
                        4. preparations 给出行前准备；notices 标明天气、票价、营业时间和路线等实时信息需再次核实。
                        不得输出结构定义之外的字段。
                        """)
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .call()
                .entity(TravelReport.class);
        log.info("travelReport: {}", travelReport);
        return travelReport;
    }

    /**
     * 生成结构化旅行报告并导出 PDF。
     */
    public String doChatWithReportPdf(String message, String chatId) {
        TravelReport report = doChatWithReport(message, chatId);
        String destination = report.destination() == null || report.destination().isBlank()
                ? "旅迹AI"
                : report.destination();
        String fileName = destination + "旅行计划.pdf";
        return new PDFGenerationTool().generatePDF(fileName, report.toPdfContent());
    }

    // AI 知识库问答功能（第二阶段再替换为旅行知识库）

    @Resource
    @Lazy
    private VectorStore travelAppVectorStore;

    @Resource
    private Advisor travelAppRagCloudAdvisor;

    @Resource
    private VectorStore pgVectorVectorStore;

    @Resource
    private QueryRewriter queryRewriter;

    /**
     * 和 RAG 知识库进行对话
     *
     * @param message
     * @param chatId
     * @return
     */
    public String doChatWithRag(String message, String chatId) {
        // 查询重写
        String rewrittenMessage = queryRewriter.doQueryRewrite(message);
        ChatResponse chatResponse = chatClient
                .prompt()
                // 使用改写后的查询
                .user(rewrittenMessage)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                // 开启日志，便于观察效果
                .advisors(new MyLoggerAdvisor())
                // 应用 RAG 知识库问答
                .advisors(new QuestionAnswerAdvisor(travelAppVectorStore))
                // 应用 RAG 检索增强服务（基于云知识库服务）
//                .advisors(travelAppRagCloudAdvisor)
                // 应用 RAG 检索增强服务（基于 PgVector 向量存储）
//                .advisors(new QuestionAnswerAdvisor(pgVectorVectorStore))
                // 应用自定义的 RAG 检索增强服务（文档查询器 + 上下文增强器）
//                .advisors(
//                        TravelAppRagCustomAdvisorFactory.createTravelAppRagCustomAdvisor(
//                                travelAppVectorStore, "行前准备"
//                        )
//                )
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    // AI 调用工具能力
    @Resource
    private ToolCallback[] allTools;

    /**
     * AI 旅行规划功能（支持调用工具）
     *
     * @param message
     * @param chatId
     * @return
     */
    public String doChatWithTools(String message, String chatId) {
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                // 开启日志，便于观察效果
                .advisors(new MyLoggerAdvisor())
                .toolCallbacks(allTools)
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    // AI 调用 MCP 服务

    @Resource
    private ToolCallbackProvider toolCallbackProvider;

    /**
     * AI 旅行规划功能（调用 MCP 服务）
     *
     * @param message
     * @param chatId
     * @return
     */
    public String doChatWithMcp(String message, String chatId) {
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                // 开启日志，便于观察效果
                .advisors(new MyLoggerAdvisor())
                .toolCallbacks(toolCallbackProvider)
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }
}
