package com.allergyllm.platform.profile.dto;

import com.allergyllm.platform.profile.UserProfile;

public record ProfileView(Long profileId, Long ownerUserId, String profileName, String relationToOwner,
                          String remark, Integer isDefault, Integer profileStatus, String permission) {

    public static ProfileView from(UserProfile profile, String permission) {
        return new ProfileView(profile.getProfileId(), profile.getOwnerUserId(), profile.getProfileName(),
                profile.getRelationToOwner(), profile.getRemark(), profile.getIsDefault(),
                profile.getProfileStatus(), permission);
    }
}
