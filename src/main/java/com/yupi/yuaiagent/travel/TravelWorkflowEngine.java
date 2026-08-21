package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.agent.OrchestratorAgent;
import com.yupi.yuaiagent.agent.RequirementAgent;
import com.yupi.yuaiagent.agent.TravelPlannerAgent;
import com.yupi.yuaiagent.travel.model.*;
import com.yupi.yuaiagent.travel.repository.TravelConversationRepository;
import com.yupi.yuaiagent.travel.repository.TravelMessageRepository;
import com.yupi.yuaiagent.tools.PDFGenerationTool;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class TravelWorkflowEngine {
    private static final long SSE_TIMEOUT = 300_000L;
    private static final int MAX_RECENT_TURNS = 8;
    private static final double MIN_CONFIDENCE = 0.60;
    private static final Pattern TOOL_NAME_PATTERN = Pattern.compile("工具\\s+([\\w.-]+)");

    private final OrchestratorAgent orchestratorAgent;
    private final RequirementAgent requirementAgent;
    private final TravelRequirementMerger merger;
    private final TravelRequirementValidator validator;
    private final TravelConversationRepository conversations;
    private final TravelMessageRepository messages;
    private final ToolCallback[] travelTools;
    private final ToolCallbackProvider toolCallbackProvider;
    private final ChatModel chatModel;
    private final Map<String, Object> locks = new ConcurrentHashMap<>();

    public TravelWorkflowEngine(OrchestratorAgent orchestratorAgent, RequirementAgent requirementAgent,
                                TravelRequirementMerger merger, TravelRequirementValidator validator,
                                TravelConversationRepository conversations, TravelMessageRepository messages,
                                @Qualifier("travelTools") ToolCallback[] travelTools,
                                ToolCallbackProvider toolCallbackProvider, ChatModel dashscopeChatModel) {
        this.orchestratorAgent = orchestratorAgent;
        this.requirementAgent = requirementAgent;
        this.merger = merger;
        this.validator = validator;
        this.conversations = conversations;
        this.messages = messages;
        this.travelTools = travelTools;
        this.toolCallbackProvider = toolCallbackProvider;
        this.chatModel = dashscopeChatModel;
    }

    @PostConstruct
    void recoverInterruptedPlanning() {
        conversations.recoverInterruptedPlanning();
    }

    public SseEmitter handleMessage(String message, String chatId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        CompletableFuture.runAsync(() -> processMessage(message, chatId, emitter));
        return emitter;
    }

    private void processMessage(String message, String chatId, SseEmitter emitter) {
        if (!validChatId(chatId)) {
            sendAndComplete(emitter, "error", "chatId 必须是有效的 UUID");
            return;
        }
        if (message == null || message.isBlank()) {
            sendAndComplete(emitter, "error", "message 不能为空");
            return;
        }
        synchronized (locks.computeIfAbsent(chatId, key -> new Object())) {
            try {
                TravelConversation conversation = conversations.getOrCreate(chatId);
                if (conversation.stage() == PlanningStage.PLANNING) {
                    persistAndSend(emitter, chatId, "ASSISTANT", "ERROR", "error",
                            "当前旅行计划正在生成，请等待任务完成");
                    emitter.complete();
                    return;
                }
                if (conversation.stage() == PlanningStage.COMPLETED) {
                    persistAndSend(emitter, chatId, "ASSISTANT", "QUESTION", "question",
                            "本次旅行计划已经完成。如需规划新的行程，请点击“新建”创建新会话。");
                    emitter.complete();
                    return;
                }
                if (conversation.stage() == PlanningStage.ERROR) {
                    PlanningStage recoveredStage = validator.isComplete(conversation.requirement())
                            ? PlanningStage.AWAITING_CONFIRMATION : PlanningStage.COLLECTING;
                    conversations.updateStage(chatId, recoveredStage);
                    conversation = new TravelConversation(conversation.id(), recoveredStage,
                            conversation.requirement(), conversation.lastResult(),
                            conversation.createdAt(), conversation.updatedAt());
                }
                List<ConversationTurn> recentTurns = messages.findRecentTurns(chatId, MAX_RECENT_TURNS);
                messages.add(chatId, "USER", "USER", message);

                long startedAt = System.currentTimeMillis();
                OrchestrationDecision fastDecision = fastRoute(conversation.stage(), message);
                OrchestrationDecision decision = fastDecision != null ? fastDecision
                        : normalizeDecision(orchestratorAgent.decide(new OrchestrationContext(
                                conversation.stage(), conversation.requirement(), recentTurns, message)), message);
                log.info("travel_orchestration chatId={} stage={} intent={} route={} change={} confidence={} durationMs={} reason={}",
                        chatId, conversation.stage(), decision.intent(), decision.route(),
                        decision.hasRequirementChange(), decision.confidence(),
                        System.currentTimeMillis() - startedAt, decision.reason());
                dispatch(conversation, recentTurns, message, decision, emitter);
            } catch (Exception error) {
                handleTurnFailure(chatId, emitter, "本轮需求处理失败，请稍后重试：" + safeMessage(error));
            }
        }
    }

    OrchestrationDecision normalizeDecision(OrchestrationDecision decision) {
        return normalizeDecision(decision, null);
    }

    OrchestrationDecision normalizeDecision(OrchestrationDecision decision, String userMessage) {
        boolean potentialChange = containsPotentialRequirementChange(userMessage);
        if (potentialChange) {
            return new OrchestrationDecision(UserIntent.MODIFY_REQUIREMENT, AgentRoute.REQUIREMENT_AGENT,
                    true, decision == null ? 1.0 : decision.confidence(), "用户表达中包含需求修改信号");
        }
        if (isExplicitConfirmation(userMessage)) {
            return new OrchestrationDecision(UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT,
                    false, 1.0, "命中明确确认表达");
        }
        if (decision != null && (decision.hasRequirementChange() || decision.intent() == UserIntent.MODIFY_REQUIREMENT)) {
            return new OrchestrationDecision(UserIntent.MODIFY_REQUIREMENT, AgentRoute.REQUIREMENT_AGENT,
                    true, decision.confidence(), decision.reason());
        }
        if (decision == null || !decision.valid() || decision.confidence() < MIN_CONFIDENCE) {
            return OrchestrationDecision.safeFallback(decision == null ? "编排结果为空" : "编排置信度不足");
        }
        AgentRoute safeRoute = switch (decision.intent()) {
            case CONFIRM -> AgentRoute.PLANNER_AGENT;
            case REJECT, CANCEL -> AgentRoute.WORKFLOW_REPLY;
            default -> AgentRoute.REQUIREMENT_AGENT;
        };
        return new OrchestrationDecision(decision.intent(), safeRoute, false,
                decision.confidence(), decision.reason());
    }

    OrchestrationDecision fastRoute(PlanningStage stage, String message) {
        boolean potentialChange = containsPotentialRequirementChange(message);
        if (isExplicitConfirmation(message) && !potentialChange) {
            return new OrchestrationDecision(UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT,
                    false, 1.0, "命中确定性确认规则");
        }
        if (stage == PlanningStage.COLLECTING) {
            return new OrchestrationDecision(UserIntent.PROVIDE_INFORMATION, AgentRoute.REQUIREMENT_AGENT,
                    potentialChange, 1.0, "需求收集阶段直接路由，跳过编排模型调用");
        }
        if (potentialChange) {
            return new OrchestrationDecision(UserIntent.MODIFY_REQUIREMENT, AgentRoute.REQUIREMENT_AGENT,
                    true, 1.0, "命中确定性需求补充或修改规则");
        }
        if (isExplicitConfirmation(message)) {
            return new OrchestrationDecision(UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT,
                    false, 1.0, "命中确定性确认规则");
        }
        return null;
    }

    private boolean containsPotentialRequirementChange(String message) {
        if (message == null || message.isBlank()) return false;
        return List.of("改", "换", "不要", "取消", "增加", "减少", "预算", "人数", "个人",
                        "天", "PDF", "pdf", "出发地", "目的地", "节奏", "偏好")
                .stream().anyMatch(message::contains);
    }

    private boolean isExplicitConfirmation(String message) {
        if (message == null || message.isBlank()) return false;
        String normalized = message.replaceAll("[\\s，。！？,.!]", "").toLowerCase();
        return List.of("确认", "可以", "可以的", "没问题", "好的", "好", "同意", "开始规划",
                        "开始生成", "请为我生成", "为我生成", "生成吧", "就这么定了", "就按这个方案",
                        "按这个方案生成", "按此生成")
                .stream().anyMatch(phrase -> normalized.equals(phrase) || normalized.startsWith(phrase));
    }

    private void dispatch(TravelConversation conversation, List<ConversationTurn> turns, String message,
                          OrchestrationDecision decision, SseEmitter emitter) {
        switch (decision.route()) {
            case PLANNER_AGENT -> handlePlannerRoute(conversation, message, emitter);
            case WORKFLOW_REPLY -> handleWorkflowReply(conversation, decision.intent(), emitter);
            case REQUIREMENT_AGENT -> handleRequirementRoute(conversation, turns, message, decision.intent(), emitter);
        }
    }

    private void handlePlannerRoute(TravelConversation conversation, String message, SseEmitter emitter) {
        List<String> missing = validator.findMissingFields(conversation.requirement());
        if (conversation.stage() == PlanningStage.COLLECTING
                && missing.equals(List.of("是否生成PDF"))
                && isExplicitConfirmation(message)) {
            TravelRequirement requirement = withGeneratePdf(conversation.requirement(), true);
            String summary = generateConfirmationSummary(requirement);
            saveResult(conversation.id(), PlanningStage.AWAITING_CONFIRMATION, requirement, List.of(), summary);
            persistStreamAndComplete(emitter, conversation.id(), "CONFIRMATION", "confirm", summary);
            return;
        }
        if (!canStartPlanning(conversation)) {
            String reply = missing.isEmpty()
                    ? "当前还没有需要确认的旅行需求，请先告诉我想调整或规划的内容。"
                    : fallbackQuestion(missing);
            PlanningStage next = missing.isEmpty() ? conversation.stage() : PlanningStage.COLLECTING;
            saveResult(conversation.id(), next, conversation.requirement(), missing, reply);
            persistStreamAndComplete(emitter, conversation.id(), "QUESTION", "question", reply);
            return;
        }
        startPlanning(new ConfirmedTravelTask(conversation.id(), conversation.requirement()), emitter);
    }

    boolean canStartPlanning(TravelConversation conversation) {
        return conversation != null
                && conversation.stage() == PlanningStage.AWAITING_CONFIRMATION
                && validator.isComplete(conversation.requirement());
    }

    private void handleWorkflowReply(TravelConversation conversation, UserIntent intent, SseEmitter emitter) {
        PlanningStage next = intent == UserIntent.CANCEL ? PlanningStage.COLLECTING : conversation.stage();
        String reply = intent == UserIntent.CANCEL
                ? "已暂停本次确认，现有需求会为你保留。你可以继续修改，或者新建一场会话。"
                : "没问题，暂时不会开始规划。你可以直接告诉我希望修改哪一项。";
        List<String> missing = validator.findMissingFields(conversation.requirement());
        saveResult(conversation.id(), next, conversation.requirement(), missing, reply);
        persistStreamAndComplete(emitter, conversation.id(), "QUESTION", "question", reply);
    }

    private void handleRequirementRoute(TravelConversation conversation, List<ConversationTurn> turns,
                                        String message, UserIntent intent, SseEmitter emitter) {
        RequirementTurnResult agentResult = requirementAgent.handle(new RequirementAgentContext(
                conversation.requirement(), turns, message, intent));
        if (intent == UserIntent.ASK_REQUIREMENT_QUESTION) {
            replyWithoutChangingRequirement(conversation, nonBlankOr(agentResult.suggestedReply(),
                    "你可以直接告诉我想查询或修改哪一项旅行条件。"), emitter);
            return;
        }
        if (!agentResult.understood()) {
            replyWithoutChangingRequirement(conversation, nonBlankOr(agentResult.suggestedReply(),
                    "我还没准确理解你的意思，可以换一种方式告诉我想补充或修改的旅行条件吗？"), emitter);
            return;
        }

        TravelRequirement merged = merger.merge(conversation.requirement(), agentResult.patch());
        List<String> missing = validator.findMissingFields(merged);
        if (!missing.isEmpty()) {
            String reply = validator.replyAddressesMissingField(agentResult.suggestedReply(), missing)
                    ? agentResult.suggestedReply() : fallbackQuestion(missing);
            saveResult(conversation.id(), PlanningStage.COLLECTING, merged, missing, reply);
            persistStreamAndComplete(emitter, conversation.id(), "QUESTION", "question", reply);
            return;
        }
        String summary = generateConfirmationSummary(merged);
        saveResult(conversation.id(), PlanningStage.AWAITING_CONFIRMATION, merged, List.of(), summary);
        persistStreamAndComplete(emitter, conversation.id(), "CONFIRMATION", "confirm", summary);
    }

    private void replyWithoutChangingRequirement(TravelConversation conversation, String reply, SseEmitter emitter) {
        List<String> missing = validator.findMissingFields(conversation.requirement());
        saveResult(conversation.id(), conversation.stage(), conversation.requirement(), missing, reply);
        persistStreamAndComplete(emitter, conversation.id(), "QUESTION", "question", reply);
    }

    private void saveResult(String chatId, PlanningStage stage, TravelRequirement requirement,
                            List<String> missing, String reply) {
        RequirementResult result = new RequirementResult(requirement, missing.isEmpty(), missing, reply, stage);
        conversations.update(chatId, stage, requirement, result);
    }

    private void startPlanning(ConfirmedTravelTask task, SseEmitter emitter) {
        conversations.updateStage(task.conversationId(), PlanningStage.PLANNING);
        TravelPlannerAgent planner = new TravelPlannerAgent(
                travelTools, toolCallbackProvider.getToolCallbacks(), chatModel);
        persistAndSend(emitter, task.conversationId(), "ASSISTANT", "PLANNING", "planning",
                "需求已确认，旅迹 AI 开始生成旅行计划");
        CompletableFuture.runAsync(() -> planner.runWithCallbacks(
                buildPlannerPrompt(task),
                step -> {
                    // 最终正文统一由 done 事件交付，step 只展示真实工具进度。
                    if (planner.getFinalResult() == null) {
                        String visibleStep = toVisibleStep(step);
                        if (visibleStep != null) {
                            persistAndSend(emitter, task.conversationId(), "ASSISTANT",
                                    "PROGRESS", "step", visibleStep);
                        }
                    }
                },
                () -> {
                    String completePlan = toPlainText(planner.synthesizeFinalResult());
                    String finalResult = completePlan;
                    if (Boolean.TRUE.equals(task.requirement().generatePdf())) {
                        persistAndSend(emitter, task.conversationId(), "ASSISTANT",
                                "PROGRESS", "step", "正在生成可下载的旅行计划 PDF");
                        String pdfResult = new PDFGenerationTool().generatePDF(
                                task.conversationId() + ".pdf", completePlan);
                        if (pdfResult.startsWith("Error")) {
                            throw new IllegalStateException("PDF 生成失败：" + pdfResult);
                        }
                        finalResult = "您的旅游规划如下：\n\n[[PDF_URL:/api/ai/travel/conversations/"
                                + task.conversationId() + "/pdf]]";
                    }
                    conversations.updateStage(task.conversationId(), PlanningStage.COMPLETED);
                    persistStreamAndComplete(emitter, task.conversationId(), "FINAL", "done", finalResult);
                },
                error -> handlePlanningFailure(task.conversationId(), emitter,
                        "旅行规划失败：" + safeMessage(error))));
    }

    public TravelConversationView getConversation(String chatId) {
        requireValidChatId(chatId);
        return conversations.find(chatId)
                .map(item -> new TravelConversationView(item.id(), item.stage(), item.requirement(),
                        item.lastResult(), messages.findAll(chatId))).orElse(null);
    }

    public void deleteConversation(String chatId) {
        requireValidChatId(chatId);
        synchronized (locks.computeIfAbsent(chatId, key -> new Object())) {
            conversations.delete(chatId);
        }
    }

    public java.nio.file.Path getPdfPath(String chatId) {
        requireValidChatId(chatId);
        return java.nio.file.Paths.get(com.yupi.yuaiagent.constant.FileConstant.FILE_SAVE_DIR,
                "pdf", chatId + ".pdf").toAbsolutePath().normalize();
    }

    RequirementResult getResult(String chatId) {
        return conversations.find(chatId).map(TravelConversation::lastResult).orElse(null);
    }

    PlanningStage getStage(String chatId) {
        return conversations.find(chatId).map(TravelConversation::stage).orElse(null);
    }

    List<ConversationTurn> getRecentTurns(String chatId) {
        return messages.findRecentTurns(chatId, MAX_RECENT_TURNS);
    }

    void clearSessions() {
        conversations.deleteAll();
        locks.clear();
    }

    private String fallbackQuestion(List<String> missing) {
        String first = missing.getFirst();
        String question = switch (first) {
            case "出发地" -> "你准备从哪里出发？";
            case "具体目的地" -> "这次想去哪个具体城市或地区？";
            case "旅行天数" -> "大约准备玩几天？";
            case "出行人数" -> "这次一共有几个人同行？";
            case "总预算" -> "这次旅行的总预算大约是多少？";
            case "兴趣偏好" -> "更喜欢自然风景、美食探店，还是历史文化等体验？";
            case "行程节奏" -> "希望行程轻松、均衡，还是紧凑一些？";
            case "是否生成PDF" -> "是否需要生成 PDF 版行程单？如无特别说明，我会默认生成。";
            default -> "还想补充哪些旅行条件？";
        };
        if (missing.size() == 1) return question;
        return question + "另外也请补充一下" + missing.get(1) + "。";
    }

    private TravelRequirement withGeneratePdf(TravelRequirement r, boolean generatePdf) {
        return new TravelRequirement(r.departure(), r.destination(), r.destinationHint(), r.days(),
                r.travelers(), r.budget(), r.preferences(), r.pace(), generatePdf).normalized();
    }

    static String toPlainText(String content) {
        if (content == null) return "";
        return content
                .replaceAll("(?s)```(?:[a-zA-Z0-9_-]+)?\\s*(.*?)```", "$1")
                .replaceAll("(?m)^\\s*#{1,6}\\s+", "")
                .replaceAll("(?m)^\\s*>\\s?", "")
                .replaceAll("(?m)^\\s*[-*_]{3,}\\s*$", "")
                .replaceAll("\\[([^]]+)]\\((https?://[^)]+)\\)", "$1（$2）")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replaceAll("(?m)^\\s*[-*+]\\s+", "• ")
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String buildConfirmation(TravelRequirement requirement) {
        return """
                我已经了解得差不多啦，请你最后确认一下：
                从%s出发，去%s玩%d天，共%d人；总预算%s元，喜欢%s，希望行程%s。%s
                如果没问题，回复“确认”或其他明确同意的表达，我就开始查询地点和路线并制作详细计划。
                """.formatted(requirement.departure(), requirement.destination(), requirement.days(),
                requirement.travelers(), requirement.budget().stripTrailingZeros().toPlainString(),
                String.join("、", requirement.preferences()), requirement.pace(),
                Boolean.TRUE.equals(requirement.generatePdf()) ? "最后需要生成 PDF。" : "目前不生成 PDF。");
    }

    private String generateConfirmationSummary(TravelRequirement requirement) {
        try {
            ConfirmationSummaryResult result = requirementAgent.generateConfirmationSummary(
                    new ConfirmationSummaryContext(requirement));
            if (validator.isValidConfirmationSummary(result.summary(), requirement)) {
                return result.summary().trim();
            }
            log.warn("travel_confirmation_summary_invalid, falling back to deterministic template");
        } catch (Exception error) {
            log.warn("travel_confirmation_summary_failed, falling back to deterministic template: {}",
                    safeMessage(error));
        }
        return buildConfirmation(requirement);
    }

    private String buildPlannerPrompt(ConfirmedTravelTask task) {
        TravelRequirement r = task.requirement();
        return """
                会话编号：%s
                请根据以下已经由用户确认的需求制定完整旅行计划：
                出发地：%s
                目的地：%s
                天数：%d 天
                人数：%d 人
                总预算：%s 元
                兴趣偏好：%s
                行程节奏：%s
                最终是否生成 PDF：%s
                请使用地图工具核实必要地点和关键路线，按区域安排每日行程，控制总预算并提供行前准备与注意事项。
                %s
                """.formatted(task.conversationId(), r.departure(), r.destination(), r.days(), r.travelers(),
                r.budget().stripTrailingZeros().toPlainString(), String.join("、", r.preferences()), r.pace(),
                Boolean.TRUE.equals(r.generatePdf()) ? "是" : "否",
                Boolean.TRUE.equals(r.generatePdf()) ? "完成正文后必须调用 generatePDF 生成旅行计划 PDF。"
                        : "用户未要求 PDF，不要调用 generatePDF。");
    }

    String toVisibleStep(String step) {
        if (step == null || step.isBlank()) return null;
        Matcher matcher = TOOL_NAME_PATTERN.matcher(step);
        if (!matcher.find()) {
            if (step.contains("达到最大步骤")) return "正在汇总已核实的信息并生成最终旅行方案";
            return null;
        }
        String toolName = matcher.group(1);
        String action = visibleToolAction(toolName);
        int separator = step.indexOf(':');
        String prefix = separator > 0 ? step.substring(0, separator) : "当前步骤";
        return prefix + "：" + action;
    }

    private String visibleToolAction(String toolName) {
        String normalized = toolName.toLowerCase();
        if (normalized.contains("terminate")) return "正在整理并检查最终旅行方案";
        if (normalized.contains("generatepdf")) return "正在生成可下载的旅行计划 PDF";
        if (normalized.contains("weather")) return "正在查询目的地天气信息";
        if (normalized.contains("direction") || normalized.contains("route")) return "正在规划地点之间的交通路线";
        if (normalized.contains("distance")) return "正在计算景点之间的距离与通行成本";
        if (normalized.contains("geo")) return "正在核实目的地与核心地点的位置";
        if (normalized.contains("search") || normalized.contains("around")) return "正在搜索景点、餐饮与旅行资料";
        if (normalized.contains("scrape")) return "正在阅读并核实公开旅行资料";
        if (normalized.contains("download")) return "正在下载规划所需的公开资料";
        if (normalized.contains("readfile")) return "正在读取旅行规划资料";
        if (normalized.contains("writefile")) return "正在整理旅行规划文档";
        return "正在执行“" + toolName + "”并核实结果";
    }

    private void handleTurnFailure(String chatId, SseEmitter emitter, String message) {
        try {
            if (validChatId(chatId) && conversations.find(chatId).isPresent())
                persistAndSend(emitter, chatId, "ASSISTANT", "ERROR", "error", message);
            else send(emitter, "error", message);
        } catch (Exception ignored) { send(emitter, "error", message); }
        emitter.complete();
    }

    private void handlePlanningFailure(String chatId, SseEmitter emitter, String message) {
        try {
            conversations.updateStage(chatId, PlanningStage.ERROR);
            persistAndSend(emitter, chatId, "ASSISTANT", "ERROR", "error", message);
        } catch (Exception ignored) { send(emitter, "error", message); }
        emitter.complete();
    }

    private void persistAndSend(SseEmitter emitter, String chatId, String role, String type, String event, String data) {
        messages.add(chatId, role, type, data);
        send(emitter, event, data);
    }

    /** 用户可见回复先持久化；逐字展示节奏由前端字符队列控制，避免阻塞后端工作线程。 */
    private void persistStreamAndComplete(SseEmitter emitter, String chatId, String type, String event, String data) {
        messages.add(chatId, "ASSISTANT", type, data);
        send(emitter, "delta", data);
        send(emitter, event, data);
        emitter.complete();
    }

    private String nonBlankOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private void requireValidChatId(String chatId) {
        if (!validChatId(chatId)) throw new IllegalArgumentException("chatId 必须是有效的 UUID");
    }

    private boolean validChatId(String chatId) {
        if (chatId == null || chatId.isBlank()) return false;
        try { UUID.fromString(chatId); return true; }
        catch (IllegalArgumentException e) { return false; }
    }

    private void sendAndComplete(SseEmitter emitter, String event, String data) {
        send(emitter, event, data);
        emitter.complete();
    }

    private void send(SseEmitter emitter, String event, String data) {
        try { emitter.send(SseEmitter.event().name(event).data(data)); }
        catch (IOException | IllegalStateException e) { emitter.completeWithError(e); }
    }

    private String safeMessage(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
