package com.yupi.yuaiagent.travel;

import com.yupi.yuaiagent.travel.model.RequirementField;
import com.yupi.yuaiagent.travel.model.RequirementPatch;
import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
public class TravelRequirementMerger {

    public TravelRequirement merge(TravelRequirement current, RequirementPatch patch) {
        TravelRequirement base = current == null
                ? new TravelRequirement(null, null, null, null, null, null, List.of(), null, null)
                : current.normalized();
        RequirementPatch change = patch == null ? RequirementPatch.empty() : patch;
        Set<RequirementField> clear = change.clearFields();

        List<String> preferences = clear.contains(RequirementField.PREFERENCES)
                ? List.of()
                : change.preferences() != null && !change.preferences().isEmpty()
                    ? change.preferences() : base.preferences();

        return new TravelRequirement(
                value(base.departure(), change.departure(), clear, RequirementField.DEPARTURE),
                value(base.destination(), change.destination(), clear, RequirementField.DESTINATION),
                value(base.destinationHint(), change.destinationHint(), clear, RequirementField.DESTINATION_HINT),
                value(base.days(), change.days(), clear, RequirementField.DAYS),
                value(base.travelers(), change.travelers(), clear, RequirementField.TRAVELERS),
                value(base.budget(), change.budget(), clear, RequirementField.BUDGET),
                preferences,
                value(base.pace(), change.pace(), clear, RequirementField.PACE),
                value(base.generatePdf(), change.generatePdf(), clear, RequirementField.GENERATE_PDF)
        ).normalized();
    }

    private <T> T value(T oldValue, T newValue, Set<RequirementField> clear, RequirementField field) {
        if (clear.contains(field)) return null;
        return newValue != null ? newValue : oldValue;
    }
}
