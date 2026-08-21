package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.ConversationTurn;
import com.yupi.yuaiagent.travel.model.PlanningStage;
import com.yupi.yuaiagent.travel.model.RequirementResult;
import com.yupi.yuaiagent.travel.model.TravelConversationView;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.nio.file.Path;

/** 保持现有接口兼容；实际三 Agent 编排由 TravelWorkflowEngine 完成。 */
@Service
public class TravelPlanningService {
    private final TravelWorkflowEngine workflowEngine;

    public TravelPlanningService(TravelWorkflowEngine workflowEngine) {
        this.workflowEngine = workflowEngine;
    }

    public SseEmitter handleMessage(String message, String chatId) {
        return workflowEngine.handleMessage(message, chatId);
    }

    public TravelConversationView getConversation(String chatId) {
        return workflowEngine.getConversation(chatId);
    }

    public void deleteConversation(String chatId) {
        workflowEngine.deleteConversation(chatId);
    }

    public Path getPdfPath(String chatId) {
        return workflowEngine.getPdfPath(chatId);
    }

    RequirementResult getResult(String chatId) { return workflowEngine.getResult(chatId); }
    PlanningStage getStage(String chatId) { return workflowEngine.getStage(chatId); }
    List<ConversationTurn> getRecentTurns(String chatId) { return workflowEngine.getRecentTurns(chatId); }
    void clearSessions() { workflowEngine.clearSessions(); }
}
