package com.yupi.yuaiagent.agent;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;

/**
 * 旅迹 AI 自主旅行规划智能体
 */
@Deprecated
public class TravelManus extends TravelPlannerAgent {

    public TravelManus(ToolCallback[] travelTools, ToolCallback[] mcpTools, ChatModel dashscopeChatModel) {
        super(travelTools, mcpTools, dashscopeChatModel);
        setName("travelManus");
    }
}
