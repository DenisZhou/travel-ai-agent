package com.yupi.yuaiagent.travel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TravelPlanPlainTextTest {

    @Test
    void shouldRemoveMarkdownSyntaxFromFinalPlan() {
        String markdown = """
                ## 第一天
                **上午**：游览西湖
                - 断桥残雪
                > 出发前复核天气
                ---
                参考：[官方网站](https://example.com)
                """;

        String plain = TravelWorkflowEngine.toPlainText(markdown);

        assertFalse(plain.contains("##"));
        assertFalse(plain.contains("**"));
        assertFalse(plain.contains("---"));
        assertEquals("第一天\n上午：游览西湖\n• 断桥残雪\n出发前复核天气\n\n参考：官方网站（https://example.com）", plain);
    }
}
