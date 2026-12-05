package com.flight.profile.service;

import com.flight.profile.dto.ContactUpdateRequest;
import com.flight.profile.dto.PassportUpdateRequest;
import com.flight.profile.dto.ProfileRequest;
import com.flight.profile.dto.ProfileResponse;

import java.util.List;

public interface ProfileService {

    ProfileResponse getProfileByUserId(Long userId, Long requestingUserId, String requestingRole);

    ProfileResponse getProfileById(Long id, Long requestingUserId, String requestingRole);

    ProfileResponse createProfile(ProfileRequest request, Long requestingUserId, String requestingRole);

    ProfileResponse updateProfile(Long id, ProfileRequest request, Long requestingUserId, String requestingRole);

    /**
     * Saves the signed-in customer's own profile. Addresses the record by the authenticated
     * user id (not by an internal profile id), and creates the profile when the account has
     * never had one. This is the save path used by the customer profile form.
     */
    ProfileResponse saveMyProfile(Long userId, ProfileRequest request, Long requestingUserId, String requestingRole);

    /** Saves passport details for the signed-in customer, creating the profile when needed. */
    ProfileResponse saveMyPassport(Long userId, PassportUpdateRequest request, Long requestingUserId, String requestingRole);

    ProfileResponse updatePassport(Long id, PassportUpdateRequest request, Long requestingUserId, String requestingRole);

    ProfileResponse updateContact(Long id, ContactUpdateRequest request, Long requestingUserId, String requestingRole);

    List<ProfileResponse> searchProfiles(String query, String requestingRole);

    List<ProfileResponse> getAllProfiles(String requestingRole);

    void deleteProfile(Long id, String requestingRole);
}
