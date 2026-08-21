package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class TravelRequirementValidator {

    private static final Map<String, List<String>> REPLY_KEYWORDS = Map.of(
            "出发地", List.of("出发", "哪里来"),
            "具体目的地", List.of("目的地", "哪里", "城市", "地区"),
            "旅行天数", List.of("几天", "天数", "多久"),
            "出行人数", List.of("人数", "几个人", "同行"),
            "总预算", List.of("预算", "花费"),
            "兴趣偏好", List.of("喜欢", "偏好", "体验", "风景", "美食", "人文"),
            "行程节奏", List.of("节奏", "轻松", "紧凑", "充实"),
            "是否生成PDF", List.of("PDF", "pdf", "行程单", "文档", "下载"));

    public List<String> findMissingFields(TravelRequirement requirement) {
        List<String> missing = new ArrayList<>();
        if (requirement == null || requirement.departure() == null) missing.add("出发地");
        if (requirement == null || requirement.destination() == null) missing.add("具体目的地");
        if (requirement == null || requirement.days() == null) missing.add("旅行天数");
        if (requirement == null || requirement.travelers() == null) missing.add("出行人数");
        if (requirement == null || requirement.budget() == null) missing.add("总预算");
        if (requirement == null || requirement.preferences() == null || requirement.preferences().isEmpty()) missing.add("兴趣偏好");
        if (requirement == null || requirement.pace() == null) missing.add("行程节奏");
        if (requirement == null || requirement.generatePdf() == null) missing.add("是否生成PDF");
        return missing;
    }

    public boolean isComplete(TravelRequirement requirement) {
        return findMissingFields(requirement).isEmpty();
    }

    public boolean replyAddressesMissingField(String reply, List<String> missingFields) {
        if (reply == null || reply.isBlank()) return false;
        return missingFields.stream()
                .flatMap(field -> REPLY_KEYWORDS.getOrDefault(field, List.of(field)).stream())
                .anyMatch(reply::contains);
    }

    public boolean isValidConfirmationSummary(String summary, TravelRequirement requirement) {
        if (summary == null || summary.isBlank() || !isComplete(requirement)) return false;
        String budget = requirement.budget().stripTrailingZeros().toPlainString();
        boolean containsRequiredFacts = summary.contains(requirement.departure())
                && summary.contains(requirement.destination())
                && summary.contains(String.valueOf(requirement.days()))
                && summary.contains(String.valueOf(requirement.travelers()))
                && summary.contains(budget)
                && summary.contains(requirement.pace())
                && requirement.preferences().stream().filter(Objects::nonNull).allMatch(summary::contains);
        boolean containsPdfDecision = Boolean.TRUE.equals(requirement.generatePdf())
                ? summary.toLowerCase().contains("pdf")
                : summary.toLowerCase().contains("pdf") && (summary.contains("不生成")
                        || summary.contains("无需") || summary.contains("不需要") || summary.contains("不制作"));
        return containsRequiredFacts && containsPdfDecision && summary.contains("确认");
    }
}
