package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TravelRequirementValidatorTest {

    private final TravelRequirementValidator validator = new TravelRequirementValidator();

    @Test
    void shouldFindMissingFieldsDeterministically() {
        TravelRequirement requirement = new TravelRequirement("上海", "杭州", null,
                3, 2, null, List.of(), null, false);

        assertEquals(List.of("总预算", "兴趣偏好", "行程节奏"),
                validator.findMissingFields(requirement));
        assertFalse(validator.isComplete(requirement));
    }

    @Test
    void shouldValidateNaturalReplyAgainstActualMissingFields() {
        List<String> missing = List.of("总预算", "行程节奏");

        assertTrue(validator.replyAddressesMissingField("总预算大约是多少？", missing));
        assertTrue(validator.replyAddressesMissingField("希望行程轻松还是紧凑一些？", missing));
        assertFalse(validator.replyAddressesMissingField("你从哪里出发？", missing));
    }

    @Test
    void completeRequirementShouldPass() {
        TravelRequirement requirement = new TravelRequirement("上海", "杭州", null,
                3, 2, new BigDecimal("5000"), List.of("摄影"), "轻松", false);
        assertTrue(validator.isComplete(requirement));
    }

    @Test
    void shouldRequirePdfDecision() {
        TravelRequirement requirement = new TravelRequirement("上海", "杭州", null,
                3, 2, new BigDecimal("5000"), List.of("摄影"), "轻松", null);

        assertEquals(List.of("是否生成PDF"), validator.findMissingFields(requirement));
        assertFalse(validator.isComplete(requirement));
    }

    @Test
    void shouldValidateGroundedConfirmationSummary() {
        TravelRequirement requirement = new TravelRequirement("上海", "杭州", null,
                3, 2, new BigDecimal("5000"), List.of("摄影", "美食"), "轻松", true);

        assertTrue(validator.isValidConfirmationSummary(
                "本次从上海出发前往杭州，游玩3天，共2人，总预算5000元，喜欢摄影和美食，"
                        + "行程节奏轻松，并生成PDF。请确认以上信息。", requirement));
        assertFalse(validator.isValidConfirmationSummary(
                "本次从上海前往杭州，游玩3天，共2人，请确认。", requirement));
    }

    @Test
    void shouldRequireExplicitNoPdfDecision() {
        TravelRequirement requirement = new TravelRequirement("上海", "杭州", null,
                3, 2, new BigDecimal("5000"), List.of("摄影"), "轻松", false);

        assertTrue(validator.isValidConfirmationSummary(
                "从上海前往杭州游玩3天，共2人，总预算5000元，喜欢摄影，节奏轻松，不生成PDF，请确认。",
                requirement));
        assertFalse(validator.isValidConfirmationSummary(
                "从上海前往杭州游玩3天，共2人，总预算5000元，喜欢摄影，节奏轻松，请确认。",
                requirement));
    }
}
