package com.yupi.yuaiagent.controller;

import com.yupi.yuaiagent.agent.TravelManus;
import com.yupi.yuaiagent.app.TravelApp;
import com.yupi.yuaiagent.travel.TravelPlanningService;
import com.yupi.yuaiagent.travel.model.TravelConversationView;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

@RestController
@RequestMapping("/ai")
public class AiController {

    @Resource
    private TravelApp travelApp;

    @Resource
    @Qualifier("travelTools")
    private ToolCallback[] travelTools;

    @Resource
    private ToolCallbackProvider toolCallbackProvider;

    @Resource
    private ChatModel dashscopeChatModel;

    @Resource
    private TravelPlanningService travelPlanningService;

    /**
     * 旅迹 AI 统一编排入口：收集需求、确认并启动 TravelManus。
     */
    @GetMapping("/travel/chat")
    public SseEmitter doTravelPlanning(String message, String chatId) {
        return travelPlanningService.handleMessage(message, chatId);
    }

    @GetMapping("/travel/conversations/{chatId}")
    public TravelConversationView getTravelConversation(@PathVariable String chatId) {
        return travelPlanningService.getConversation(chatId);
    }

    @DeleteMapping("/travel/conversations/{chatId}")
    public void deleteTravelConversation(@PathVariable String chatId) {
        travelPlanningService.deleteConversation(chatId);
    }

    @GetMapping("/travel/conversations/{chatId}/pdf")
    public ResponseEntity<FileSystemResource> downloadTravelPdf(@PathVariable String chatId) {
        var path = travelPlanningService.getPdfPath(chatId);
        if (!Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }
        String encodedName = java.net.URLEncoder.encode("旅迹AI旅行计划.pdf", StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                .body(new FileSystemResource(path));
    }

    /**
     * 同步调用旅迹 AI 应用
     *
     * @param message
     * @param chatId
     * @return
     */
    @GetMapping("/travel_app/chat/sync")
    public String doChatWithTravelAppSync(String message, String chatId) {
        return travelApp.doChat(message, chatId);
    }

    /**
     * 生成旅行计划 PDF。
     */
    @GetMapping("/travel_app/report/pdf")
    public String generateTravelReportPdf(String message, String chatId) {
        return travelApp.doChatWithReportPdf(message, chatId);
    }

    /**
     * SSE 流式调用旅迹 AI 应用
     *
     * @param message
     * @param chatId
     * @return
     */
    @GetMapping(value = "/travel_app/chat/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> doChatWithTravelAppSSE(String message, String chatId) {
        return travelApp.doChatByStream(message, chatId);
    }

    /**
     * SSE 流式调用旅迹 AI 应用
     *
     * @param message
     * @param chatId
     * @return
     */
    @GetMapping(value = "/travel_app/chat/server_sent_event")
    public Flux<ServerSentEvent<String>> doChatWithTravelAppServerSentEvent(String message, String chatId) {
        return travelApp.doChatByStream(message, chatId)
                .map(chunk -> ServerSentEvent.<String>builder()
                        .data(chunk)
                        .build());
    }

    /**
     * SSE 流式调用旅迹 AI 应用
     *
     * @param message
     * @param chatId
     * @return
     */
    @GetMapping(value = "/travel_app/chat/sse_emitter")
    public SseEmitter doChatWithTravelAppServerSseEmitter(String message, String chatId) {
        // 创建一个超时时间较长的 SseEmitter
        SseEmitter sseEmitter = new SseEmitter(180000L); // 3 分钟超时
        // 获取 Flux 响应式数据流并且直接通过订阅推送给 SseEmitter
        travelApp.doChatByStream(message, chatId)
                .subscribe(chunk -> {
                    try {
                        sseEmitter.send(chunk);
                    } catch (IOException e) {
                        sseEmitter.completeWithError(e);
                    }
                }, sseEmitter::completeWithError, sseEmitter::complete);
        // 返回
        return sseEmitter;
    }

    /**
     * 流式调用 Manus 超级智能体
     *
     * @param message
     * @return
     */
    @GetMapping("/travel_manus/chat")
    public SseEmitter doChatWithTravelManus(String message) {
        TravelManus travelManus = new TravelManus(
                travelTools,
                toolCallbackProvider.getToolCallbacks(),
                dashscopeChatModel
        );
        return travelManus.runStream(message);
    }
}
