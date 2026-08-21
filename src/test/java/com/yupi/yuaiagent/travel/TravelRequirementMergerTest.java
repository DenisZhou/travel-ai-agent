package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.RequirementField;
import com.yupi.yuaiagent.travel.model.RequirementPatch;
import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TravelRequirementMergerTest {

    private final TravelRequirementMerger merger = new TravelRequirementMerger();

    @Test
    void shouldOnlyChangeFieldsPresentInPatch() {
        TravelRequirement current = completeRequirement();
        RequirementPatch patch = new RequirementPatch(null, null, null, null, null,
                new BigDecimal("6000"), null, null, null, Set.of());

        TravelRequirement merged = merger.merge(current, patch);

        assertEquals("上海", merged.departure());
        assertEquals("杭州", merged.destination());
        assertEquals(3, merged.days());
        assertEquals(new BigDecimal("6000"), merged.budget());
        assertTrue(merged.generatePdf());
    }

    @Test
    void shouldSupportFalseAndExplicitClear() {
        RequirementPatch patch = new RequirementPatch(null, null, null, null, null,
                null, List.of(), null, false, Set.of(RequirementField.PREFERENCES));

        TravelRequirement merged = merger.merge(completeRequirement(), patch);

        assertFalse(merged.generatePdf());
        assertTrue(merged.preferences().isEmpty());
        assertEquals("杭州", merged.destination());
    }

    @Test
    void emptyPreferencesWithoutClearShouldKeepOldValue() {
        RequirementPatch patch = new RequirementPatch(null, null, null, null, null,
                null, List.of(), null, null, Set.of());

        TravelRequirement merged = merger.merge(completeRequirement(), patch);

        assertEquals(List.of("自然风景", "摄影"), merged.preferences());
    }

    @Test
    void shouldPreserveUnansweredPdfAndAllowExplicitClear() {
        TravelRequirement unanswered = new TravelRequirement("上海", "杭州", null, 3, 2,
                new BigDecimal("5000"), List.of("摄影"), "轻松", null);

        assertNull(merger.merge(unanswered, RequirementPatch.empty()).generatePdf());

        RequirementPatch clearPdf = new RequirementPatch(null, null, null, null, null,
                null, null, null, null, Set.of(RequirementField.GENERATE_PDF));
        assertNull(merger.merge(completeRequirement(), clearPdf).generatePdf());
    }

    private TravelRequirement completeRequirement() {
        return new TravelRequirement("上海", "杭州", null, 3, 2,
                new BigDecimal("5000"), List.of("自然风景", "摄影"), "轻松", true);
    }
}
