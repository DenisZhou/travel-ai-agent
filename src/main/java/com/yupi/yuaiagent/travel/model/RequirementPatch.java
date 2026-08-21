package com.yupi.yuaiagent.travel.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public record RequirementPatch(
        String departure,
        String destination,
        String destinationHint,
        Integer days,
        Integer travelers,
        BigDecimal budget,
        List<String> preferences,
        String pace,
        Boolean generatePdf,
        Set<RequirementField> clearFields
) {
    public RequirementPatch {
        clearFields = clearFields == null ? Set.of() : Set.copyOf(clearFields);
    }

    public static RequirementPatch empty() {
        return new RequirementPatch(null, null, null, null, null, null,
                null, null, null, Set.of());
    }
}
