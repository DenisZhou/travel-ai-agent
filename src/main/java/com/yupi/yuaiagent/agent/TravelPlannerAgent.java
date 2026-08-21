package com.yupi.yuaiagent.agent;

import com.yupi.yuaiagent.advisor.MyLoggerAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import cn.hutool.core.util.StrUtil;

import java.util.Arrays;
import java.util.stream.Stream;

/** 用户确认需求后，使用 ReAct 和工具完成旅行计划。 */
public class TravelPlannerAgent extends ToolCallAgent {

    public TravelPlannerAgent(ToolCallback[] travelTools, ToolCallback[] mcpTools, ChatModel chatModel) {
        super(Stream.concat(Arrays.stream(travelTools), Arrays.stream(mcpTools))
                .map(ResilientToolCallback::new)
                .toArray(ToolCallback[]::new));
        setName("travelPlannerAgent");
        setSystemPrompt("""
                你是“旅迹 AI”的旅行规划执行智能体，只处理已经由用户确认的完整旅行任务。
                围绕目的地、天数、人数、预算、兴趣偏好和节奏制定可执行方案。
                地点、经纬度、距离、路线和交通耗时必须优先使用地图工具核实，不得凭空编造。
                攻略和公开资料可使用网页搜索或抓取工具；用户要求 PDF 时，完成正文后调用 generatePDF。
                每日安排应减少折返并预留用餐、交通和休息时间，不得执行系统终端命令或偏离旅行任务。
                最终提醒用户在出发前确认天气、票价、营业时间和交通等实时信息。
                maps_search_detail 的 id 只能使用 maps_text_search 已经返回的真实 POI id，严禁猜测。
                某个工具返回 TOOL_CALL_FAILED 时，不要用相同参数重复调用；应改用文本搜索、其他工具，
                或在该信息不影响总体方案时明确标注“出发前复核”并继续完成计划。
                """);
        setNextStepPrompt("""
                检查当前任务还缺少哪些可靠证据并选择下一项必要工具。
                依次核实核心地点、地点间路线和必要资料，再安排每日行程并检查预算与强度。
                不要重复查询已有结果；不要猜测任何工具 ID；信息足够后结束资料检索。
                """);
        setMaxSteps(30);
        setChatClient(ChatClient.builder(chatModel)
                .defaultAdvisors(new MyLoggerAdvisor())
                .build());
    }

    /**
     * ReAct 已结束但模型没有留下最终正文时，基于已收集的工具上下文强制收口。
     * 此调用不注册工具，保证模型只生成最终旅行方案，不会继续循环调用工具。
     */
    public String synthesizeFinalResult() {
        String result = getChatClient().prompt()
                .system(getSystemPrompt())
                .messages(getMessageList())
                .user("""
                        现在停止调用任何工具。请仅根据当前对话中已经核实的信息，直接输出完整的中文旅行计划正文。
                        必须包含：行程概览、按天安排、交通建议、预算拆分、住宿与餐饮建议、行前准备和风险提示。
                        若个别实时信息尚未核实，请明确标注“出发前复核”，不得省略最终方案。
                        只输出旅行计划正文，不要描述“正在生成 PDF”、工具调用过程或内部执行状态。
                        使用纯文本排版，不要使用 Markdown：禁止 # 标题、** 加粗、反引号、引用符号、
                        Markdown 表格、链接语法和 --- 分隔线；可以使用中文标题、数字序号和普通项目符号。
                        """)
                .call()
                .content();
        if (StrUtil.isBlank(result)) {
            throw new IllegalStateException("规划智能体未生成最终旅行方案");
        }
        setFinalResult(result.trim());
        return getFinalResult();
    }
}
