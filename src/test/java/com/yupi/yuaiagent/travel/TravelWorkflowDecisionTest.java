package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.AgentRoute;
import com.yupi.yuaiagent.travel.model.OrchestrationDecision;
import com.yupi.yuaiagent.travel.model.UserIntent;
import com.yupi.yuaiagent.travel.model.PlanningStage;
import com.yupi.yuaiagent.travel.model.TravelConversation;
import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TravelWorkflowDecisionTest {

    private final TravelWorkflowEngine engine = new TravelWorkflowEngine(
            null, null, null, new TravelRequirementValidator(), null, null, null, null, null);

    @Test
    void modificationMustOverridePlannerRoute() {
        OrchestrationDecision normalized = engine.normalizeDecision(new OrchestrationDecision(
                UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT, true, 0.95, "确认中包含修改"));

        assertEquals(UserIntent.MODIFY_REQUIREMENT, normalized.intent());
        assertEquals(AgentRoute.REQUIREMENT_AGENT, normalized.route());
        assertTrue(normalized.hasRequirementChange());
    }

    @Test
    void lowConfidenceDecisionMustUseSafeRequirementRoute() {
        OrchestrationDecision normalized = engine.normalizeDecision(new OrchestrationDecision(
                UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT, false, 0.3, "不确定"));

        assertEquals(UserIntent.UNCLEAR, normalized.intent());
        assertEquals(AgentRoute.REQUIREMENT_AGENT, normalized.route());
    }

    @Test
    void modelRouteCannotOverrideIntentPolicy() {
        OrchestrationDecision normalized = engine.normalizeDecision(new OrchestrationDecision(
                UserIntent.ASK_REQUIREMENT_QUESTION, AgentRoute.PLANNER_AGENT, false, 0.9, "询问预算"));

        assertEquals(AgentRoute.REQUIREMENT_AGENT, normalized.route());
    }

    @Test
    void potentialChangeInConfirmationMustBeRoutedToRequirementAgent() {
        OrchestrationDecision normalized = engine.normalizeDecision(new OrchestrationDecision(
                UserIntent.CONFIRM, AgentRoute.PLANNER_AGENT, false, 0.95, "用户表示可以"),
                "可以，不过预算改成6000元");

        assertEquals(UserIntent.MODIFY_REQUIREMENT, normalized.intent());
        assertEquals(AgentRoute.REQUIREMENT_AGENT, normalized.route());
    }

    @Test
    void explicitGenerateRequestMustOverrideModelMisclassification() {
        OrchestrationDecision normalized = engine.normalizeDecision(new OrchestrationDecision(
                UserIntent.MODIFY_REQUIREMENT, AgentRoute.REQUIREMENT_AGENT, true, 0.92, "误判为需求修改"),
                "请为我生成");

        assertEquals(UserIntent.CONFIRM, normalized.intent());
        assertEquals(AgentRoute.PLANNER_AGENT, normalized.route());
    }

    @Test
    void visibleStepMustReflectActualTool() {
        assertEquals("Step 3：正在规划地点之间的交通路线",
                engine.toVisibleStep("Step 3: 工具 maps_direction_driving 返回的结果：ok"));
        assertEquals("Step 4：正在生成可下载的旅行计划 PDF",
                engine.toVisibleStep("Step 4: 工具 generatePDF 返回的结果：ok"));
        assertEquals("Step 5：正在整理并检查最终旅行方案",
                engine.toVisibleStep("Step 5: 工具 doTerminate 返回的结果：ok"));
    }

    @Test
    void planningRequiresAwaitingConfirmationAndCompleteRequirement() {
        TravelRequirement complete = new TravelRequirement("上海", "杭州", null, 3, 2,
                new BigDecimal("5000"), List.of("摄影"), "轻松", false);
        OffsetDateTime now = OffsetDateTime.now();

        assertTrue(engine.canStartPlanning(new TravelConversation("id", PlanningStage.AWAITING_CONFIRMATION,
                complete, null, now, now)));
        org.junit.jupiter.api.Assertions.assertFalse(engine.canStartPlanning(new TravelConversation(
                "id", PlanningStage.COLLECTING, complete, null, now, now)));
        org.junit.jupiter.api.Assertions.assertFalse(engine.canStartPlanning(new TravelConversation(
                "id", PlanningStage.AWAITING_CONFIRMATION,
                new TravelRequirement("上海", null, null, 3, 2, new BigDecimal("5000"),
                        List.of("摄影"), "轻松", false), null, now, now)));
    }

    @Test
    void collectingStageShouldSkipOrchestratorForOrdinaryInformation() {
        OrchestrationDecision decision = engine.fastRoute(PlanningStage.COLLECTING,
                "我想从上海出发去杭州玩两天");

        assertEquals(UserIntent.PROVIDE_INFORMATION, decision.intent());
        assertEquals(AgentRoute.REQUIREMENT_AGENT, decision.route());
    }

    @Test
    void deterministicConfirmationShouldSkipOrchestrator() {
        OrchestrationDecision decision = engine.fastRoute(PlanningStage.AWAITING_CONFIRMATION, "可以的");

        assertEquals(UserIntent.CONFIRM, decision.intent());
        assertEquals(AgentRoute.PLANNER_AGENT, decision.route());
    }
}
