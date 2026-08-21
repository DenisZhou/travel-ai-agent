package com.yupi.yuaiagent.app;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

@SpringBootTest
class TravelAppTest {

    @Resource
    private TravelApp travelApp;

    @Test
    void testChat() {
        String chatId = UUID.randomUUID().toString();
        // 第一轮
        String message = "我计划国庆从上海去杭州旅行";
        String answer = travelApp.doChat(message, chatId);
        // 第二轮
        message = "两个人玩三天，预算 4000 元，喜欢拍照，不想太累";
        answer = travelApp.doChat(message, chatId);
        Assertions.assertNotNull(answer);
        // 第三轮
        message = "我刚才说从哪里出发、准备去哪里？";
        answer = travelApp.doChat(message, chatId);
        Assertions.assertNotNull(answer);
    }

    @Test
    void doChatWithReport() {
        String chatId = UUID.randomUUID().toString();
        String message = "两个人从上海去杭州玩三天，预算 4000 元，喜欢拍照，行程轻松一些";
        TravelApp.TravelReport travelReport = travelApp.doChatWithReport(message, chatId);
        Assertions.assertNotNull(travelReport);
    }

    @Test
    void doChatWithRag() {
        String chatId = UUID.randomUUID().toString();
        String message = "带老人旅行时，怎样安排每天的游览强度？";
        String answer = travelApp.doChatWithRag(message, chatId);
        Assertions.assertNotNull(answer);
    }

    @Test
    void doChatWithTools() {
        // 测试联网搜索问题的答案
        testMessage("周末去上海旅行，推荐几个适合拍照的小众打卡地");

        // 测试网页抓取：旅行资料整理
        testMessage("抓取杭州文旅网站的公开信息并整理西湖游览注意事项");

        // 测试资源下载：图片下载
        testMessage("直接下载一张杭州西湖风景图片为文件");

        // 测试终端操作：执行代码
        testMessage("执行 Python3 脚本来生成数据分析报告");

        // 测试文件操作：保存旅行计划
        testMessage("保存我的杭州旅行计划为文件");

        // 测试 PDF 生成
        testMessage("生成一份杭州三日旅行计划 PDF，包含每日行程、预算和注意事项");
    }

    private void testMessage(String message) {
        String chatId = UUID.randomUUID().toString();
        String answer = travelApp.doChatWithTools(message, chatId);
        Assertions.assertNotNull(answer);
    }

    @Test
    void doChatWithMcp() {
        String chatId = UUID.randomUUID().toString();
        // 测试地图 MCP
        String message = "请通过地图工具查询杭州东站和杭州西湖的地理编码，并给出两地的驾车距离和预计耗时";
        String answer =  travelApp.doChatWithMcp(message, chatId);
        Assertions.assertNotNull(answer);
    }
}
