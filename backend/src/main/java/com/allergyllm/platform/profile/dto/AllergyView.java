package com.allergyllm.platform.profile.dto;

import com.allergyllm.platform.profile.ProfileAllergy;

import java.time.LocalDate;

public record AllergyView(Long profileAllergyId, Long allergenId, String allergenName, String reactionDesc,
                          String severityCode, String recordStatus, String sourceType,
                          LocalDate confirmedDate, String note) {

    public static AllergyView from(ProfileAllergy allergy, String allergenName) {
        return new AllergyView(allergy.getProfileAllergyId(), allergy.getAllergenId(), allergenName,
                allergy.getReactionDesc(), allergy.getSeverityCode(), allergy.getRecordStatus(),
                allergy.getSourceType(), allergy.getConfirmedDate(), allergy.getNote());
    }
}
