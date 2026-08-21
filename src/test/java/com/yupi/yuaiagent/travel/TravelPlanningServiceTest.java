package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.PlanningStage;
import com.yupi.yuaiagent.travel.model.RequirementResult;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TravelPlanningServiceTest {

    @Resource
    private TravelPlanningService travelPlanningService;

    @AfterEach
    void cleanUp() {
        travelPlanningService.clearSessions();
    }

    @Test
    void shouldHaveNaturalConversationAndResolveDestinationReference() throws Exception {
        String chatId = "a0dc92b4-3f36-49b7-adb8-f29ad5e297e9";

        RequirementResult first = awaitUpdate("我想去旅行", chatId);
        Assertions.assertEquals(PlanningStage.COLLECTING, first.stage());
        Assertions.assertFalse(first.reply().contains("请补充："));

        RequirementResult second = awaitUpdate("我想去南方的江南玩", chatId);
        Assertions.assertNull(second.requirement().destination());
        Assertions.assertNotNull(second.requirement().destinationHint());
        Assertions.assertTrue(second.reply().contains("杭州") || second.reply().contains("苏州"));

        RequirementResult third = awaitUpdate("那就杭州吧", chatId);
        Assertions.assertEquals("杭州", third.requirement().destination());
        Assertions.assertEquals(PlanningStage.COLLECTING, third.stage());
        Assertions.assertTrue(travelPlanningService.getRecentTurns(chatId).size() <= 8);
    }

    @Test
    void shouldAcceptCompleteRequirementAndAllowModification() throws Exception {
        String chatId = "5a2d187f-06bf-4f47-b9a6-0f413e00c671";
        RequirementResult complete = awaitUpdate(
                "我和朋友两个人从上海去杭州玩三天，总预算4000元，喜欢自然风景和拍照，希望行程轻松，最后生成PDF",
                chatId);
        Assertions.assertTrue(complete.complete());
        Assertions.assertEquals(PlanningStage.AWAITING_CONFIRMATION, complete.stage());
        Assertions.assertTrue(complete.requirement().generatePdf());

        RequirementResult modified = awaitUpdate("预算改成5000元", chatId);
        Assertions.assertEquals("5000", modified.requirement().budget().stripTrailingZeros().toPlainString());
        Assertions.assertEquals(PlanningStage.AWAITING_CONFIRMATION, modified.stage());
    }

    private RequirementResult awaitUpdate(String message, String chatId) throws InterruptedException {
        RequirementResult previous = travelPlanningService.getResult(chatId);
        travelPlanningService.handleMessage(message, chatId);
        long deadline = System.currentTimeMillis() + 45_000;
        while (System.currentTimeMillis() < deadline) {
            RequirementResult current = travelPlanningService.getResult(chatId);
            if (current != null && current != previous) {
                return current;
            }
            Thread.sleep(50);
        }
        Assertions.fail("旅行需求应在45秒内完成更新");
        return null;
    }
}
