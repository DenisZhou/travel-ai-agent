package com.yupi.yuaiagent.agent;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Qualifier;

@SpringBootTest
class TravelManusTest {

    @Resource
    @Qualifier("travelTools")
    private ToolCallback[] travelTools;

    @Resource
    private ToolCallbackProvider toolCallbackProvider;

    @Resource
    private ChatModel dashscopeChatModel;

    @Test
    public void run() {
        TravelManus travelManus = new TravelManus(
                travelTools,
                toolCallbackProvider.getToolCallbacks(),
                dashscopeChatModel
        );
        String userPrompt = """
                请为两位成年人制定杭州三日轻松旅行方案，预算 4000 元，喜欢自然风景和拍照。
                杭州东站进出，核心地点考虑西湖、灵隐寺、龙井村和西溪湿地。
                请通过高德地图工具核实这些地点，并仅查询“杭州东站到西湖”和“灵隐寺到龙井村”
                两段关键驾车路线的距离和预计耗时，不要查询 POI 详情或额外路线；
                按区域安排每日行程，减少折返。本次测试不需要生成 PDF。
                """;
        String answer = travelManus.run(userPrompt);
        Assertions.assertNotNull(answer);
        Assertions.assertFalse(answer.isBlank());
        Assertions.assertFalse(answer.contains("处理时遇到了错误"));
        Assertions.assertTrue(
                travelManus.getMessageList().stream()
                        .anyMatch(message -> message.toString().contains("maps_geo")),
                "TravelManus 应调用高德地理编码工具"
        );
        Assertions.assertTrue(
                travelManus.getMessageList().stream()
                        .anyMatch(message -> message.toString().contains("maps_direction_driving")),
                "TravelManus 应调用高德驾车路线工具"
        );
        Assertions.assertTrue(
                travelManus.getMessageList().stream()
                        .noneMatch(message -> message.toString().contains("executeTerminalCommand")),
                "TravelManus 不应拥有或调用终端工具"
        );
    }
}
