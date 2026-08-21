package com.yupi.yuaiagent.travel.model;

import java.math.BigDecimal;
import java.util.List;

public record TravelRequirement(
        String departure,
        String destination,
        String destinationHint,
        Integer days,
        Integer travelers,
        BigDecimal budget,
        List<String> preferences,
        String pace,
        Boolean generatePdf
) {
    public TravelRequirement normalized() {
        return new TravelRequirement(
                blankToNull(departure),
                blankToNull(destination),
                blankToNull(destinationHint),
                positiveOrNull(days),
                positiveOrNull(travelers),
                budget != null && budget.signum() > 0 ? budget : null,
                preferences == null ? List.of() : preferences.stream()
                        .filter(item -> item != null && !item.isBlank()).distinct().toList(),
                blankToNull(pace),
                generatePdf
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Integer positiveOrNull(Integer value) {
        return value != null && value > 0 ? value : null;
    }
}
