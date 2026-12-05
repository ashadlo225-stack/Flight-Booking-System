package com.flight.profile.service;

import com.flight.profile.dto.ProfileRequest;
import com.flight.profile.dto.ProfileResponse;
import com.flight.profile.entity.UserProfile;
import com.flight.profile.exception.DuplicateResourceException;
import com.flight.profile.exception.ResourceNotFoundException;
import com.flight.profile.exception.UnauthorizedException;
import com.flight.profile.repository.UserProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileServiceImplTest {

    @Mock
    private UserProfileRepository profileRepository;

    @InjectMocks
    private ProfileServiceImpl profileService;

    private UserProfile sampleProfile;

    @BeforeEach
    void setUp() {
        sampleProfile = new UserProfile();
        sampleProfile.setId(1L);
        sampleProfile.setUserId(100L);
        sampleProfile.setFullName("John Doe");
        sampleProfile.setEmail("john.doe@example.com");
        sampleProfile.setPhoneNumber("9876543210");
        sampleProfile.setAddress("123 Main St");
        sampleProfile.setDateOfBirth(LocalDate.of(1990, 1, 1));
        sampleProfile.setGender("MALE");
        sampleProfile.setNationality("Indian");
        sampleProfile.setPassportNumber("A1234567");
    }

    @Test
    @DisplayName("getProfileByUserId - Success for profile owner")
    void testGetProfileByUserId_Owner() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));

        ProfileResponse response = profileService.getProfileByUserId(100L, 100L, "CUSTOMER");

        assertNotNull(response);
        assertEquals("John Doe", response.getFullName());
        assertEquals(100L, response.getUserId());
    }

    @Test
    @DisplayName("getProfileByUserId - Throws UnauthorizedException when accessing another user's profile as customer")
    void testGetProfileByUserId_Unauthorized() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));

        assertThrows(UnauthorizedException.class, () -> profileService.getProfileByUserId(100L, 200L, "CUSTOMER"));
    }

    @Test
    @DisplayName("getProfileByUserId - Admin can access any profile")
    void testGetProfileByUserId_Admin() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));

        ProfileResponse response = profileService.getProfileByUserId(100L, 1L, "ADMIN");

        assertNotNull(response);
        assertEquals(100L, response.getUserId());
    }

    @Test
    @DisplayName("saveMyProfile - a new account can create its profile with only a name and email")
    void testSaveMyProfile_NewAccountWithOnlyName() {
        when(profileRepository.findByUserId(300L)).thenReturn(Optional.empty());
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        ProfileRequest request = new ProfileRequest();
        request.setFullName("New Customer");
        request.setEmail("new.customer@example.com");

        ProfileResponse response = profileService.saveMyProfile(300L, request, 300L, "CUSTOMER");

        assertEquals(300L, response.getUserId());
        assertEquals("New Customer", response.getFullName());
        assertNull(response.getPassportNumber());
    }

    @Test
    @DisplayName("saveMyProfile - saves every editable field including travel preferences")
    void testSaveMyProfile_AllFieldsIncludingPreferences() {
        when(profileRepository.findByUserId(300L)).thenReturn(Optional.empty());
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        ProfileRequest request = new ProfileRequest();
        request.setFullName("New Customer");
        request.setEmail("new.customer@example.com");
        request.setPhoneNumber("+91 98765 43210");
        request.setAddress("12 Park Road");
        request.setCity("Chennai");
        request.setCountry("India");
        request.setDateOfBirth(LocalDate.of(1995, 5, 20));
        request.setGender("FEMALE");
        request.setEmergencyContactName("Parent");
        request.setEmergencyContactPhone("+91 90000 00000");
        request.setPreferredSeatType("Aisle");
        request.setPreferredMeal("Vegetarian");

        ProfileResponse response = profileService.saveMyProfile(300L, request, 300L, "CUSTOMER");

        assertEquals("12 Park Road", response.getAddress());
        assertEquals("Chennai", response.getCity());
        assertEquals("India", response.getCountry());
        assertEquals(LocalDate.of(1995, 5, 20), response.getDateOfBirth());
        assertEquals("FEMALE", response.getGender());
        assertEquals("Parent", response.getEmergencyContactName());
        assertEquals("Aisle", response.getPreferredSeatType());
        assertEquals("Vegetarian", response.getPreferredMeal());
    }

    @Test
    @DisplayName("saveMyProfile - blank optional text, such as a cleared passport number, is stored as empty")
    void testSaveMyProfile_BlankOptionalFieldsAreCleared() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        ProfileRequest request = new ProfileRequest();
        request.setFullName("John Doe");
        request.setEmail("john.doe@example.com");
        request.setPassportNumber("");

        ProfileResponse response = profileService.saveMyProfile(100L, request, 100L, "CUSTOMER");

        assertNull(response.getPassportNumber());
    }

    @Test
    @DisplayName("saveMyProfile - a customer cannot save another user's profile")
    void testSaveMyProfile_OtherUserDenied() {
        ProfileRequest request = new ProfileRequest();
        request.setFullName("Intruder");

        assertThrows(UnauthorizedException.class,
                () -> profileService.saveMyProfile(100L, request, 200L, "CUSTOMER"));
        verify(profileRepository, never()).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("getProfileById - Success returns ProfileResponse")
    void testGetProfileById_Success() {
        when(profileRepository.findById(1L)).thenReturn(Optional.of(sampleProfile));

        ProfileResponse response = profileService.getProfileById(1L, 100L, "CUSTOMER");

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getProfileById - Not found throws ResourceNotFoundException")
    void testGetProfileById_NotFound() {
        when(profileRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> profileService.getProfileById(99L, 100L, "CUSTOMER"));
    }

    @Test
    @DisplayName("createProfile - Success creates profile")
    void testCreateProfile_Success() {
        ProfileRequest request = new ProfileRequest();
        request.setUserId(100L);
        request.setFullName("John Doe");
        request.setEmail("john.doe@example.com");

        when(profileRepository.existsByUserId(100L)).thenReturn(false);
        when(profileRepository.save(any(UserProfile.class))).thenReturn(sampleProfile);

        ProfileResponse response = profileService.createProfile(request, 100L, "CUSTOMER");

        assertNotNull(response);
        assertEquals("John Doe", response.getFullName());
        verify(profileRepository, times(1)).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("createProfile - Duplicate profile throws DuplicateResourceException")
    void testCreateProfile_Duplicate() {
        ProfileRequest request = new ProfileRequest();
        request.setUserId(100L);
        request.setFullName("John Doe");

        when(profileRepository.existsByUserId(100L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> profileService.createProfile(request, 100L, "CUSTOMER"));
        verify(profileRepository, never()).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("updateProfile - Updates profile successfully")
    void testUpdateProfile_Success() {
        ProfileRequest request = new ProfileRequest();
        request.setFullName("John Updated");

        when(profileRepository.findById(1L)).thenReturn(Optional.of(sampleProfile));
        when(profileRepository.save(any(UserProfile.class))).thenReturn(sampleProfile);

        ProfileResponse response = profileService.updateProfile(1L, request, 100L, "CUSTOMER");

        assertNotNull(response);
        verify(profileRepository, times(1)).save(sampleProfile);
    }

    @Test
    @DisplayName("deleteProfile - Deletes profile successfully")
    void testDeleteProfile_Success() {
        when(profileRepository.findById(1L)).thenReturn(Optional.of(sampleProfile));

        profileService.deleteProfile(1L, "ADMIN");

        verify(profileRepository, times(1)).delete(sampleProfile);
    }

    @Test
    @DisplayName("getAllProfiles - Admin can view all profiles")
    void testGetAllProfiles_Admin() {
        when(profileRepository.findAll()).thenReturn(Arrays.asList(sampleProfile));

        List<ProfileResponse> list = profileService.getAllProfiles("ADMIN");

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("getAllProfiles - Customer cannot view all profiles")
    void testGetAllProfiles_CustomerForbidden() {
        assertThrows(UnauthorizedException.class, () -> profileService.getAllProfiles("CUSTOMER"));
    }

    // ------------------------------------------------------------------
    // Customer profile save: addressed by user id, creating on first save
    // ------------------------------------------------------------------

    private ProfileRequest updateRequest() {
        ProfileRequest request = new ProfileRequest();
        request.setFullName("John Updated");
        request.setEmail("john.updated@example.com");
        request.setPhoneNumber("+91 99887 76655");
        request.setCity("Bengaluru");
        request.setCountry("India");
        request.setNationality("Indian");
        request.setPassportNumber("B7654321");
        request.setPassportExpiryDate(LocalDate.now().plusYears(5));
        request.setPassportIssuingCountry("India");
        return request;
    }

    @Test
    @DisplayName("saveMyProfile - persists multiple edited fields for the signed-in customer")
    void testSaveMyProfile_PersistsEdits() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));
        when(profileRepository.findByEmailIgnoreCase("john.updated@example.com")).thenReturn(Optional.empty());
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        ProfileResponse response = profileService.saveMyProfile(100L, updateRequest(), 100L, "CUSTOMER");

        assertEquals("John Updated", response.getFullName());
        assertEquals("john.updated@example.com", response.getEmail());
        assertEquals("Bengaluru", response.getCity());
        assertEquals("India", response.getCountry());
        assertEquals("B7654321", response.getPassportNumber());
        // Protected identity fields are never taken from the payload.
        assertEquals(100L, response.getUserId());
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("saveMyProfile - creates the profile on first save")
    void testSaveMyProfile_CreatesWhenAbsent() {
        when(profileRepository.findByUserId(200L)).thenReturn(Optional.empty());
        when(profileRepository.findByEmailIgnoreCase("john.updated@example.com")).thenReturn(Optional.empty());
        when(profileRepository.save(any(UserProfile.class))).thenAnswer(inv -> {
            UserProfile toSave = inv.getArgument(0);
            toSave.setId(9L);
            return toSave;
        });

        ProfileRequest request = updateRequest();
        request.setUserId(999L); // must be ignored: the path user id wins
        ProfileResponse response = profileService.saveMyProfile(200L, request, 200L, "CUSTOMER");

        assertEquals(200L, response.getUserId());
        assertEquals("John Updated", response.getFullName());
        verify(profileRepository).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("saveMyProfile - rejects a duplicate email owned by another user")
    void testSaveMyProfile_DuplicateEmail() {
        UserProfile other = new UserProfile();
        other.setId(2L);
        other.setUserId(300L);
        other.setEmail("john.updated@example.com");

        when(profileRepository.findByUserId(100L)).thenReturn(Optional.of(sampleProfile));
        when(profileRepository.findByEmailIgnoreCase("john.updated@example.com")).thenReturn(Optional.of(other));

        assertThrows(DuplicateResourceException.class,
                () -> profileService.saveMyProfile(100L, updateRequest(), 100L, "CUSTOMER"));
        verify(profileRepository, never()).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("saveMyProfile - a customer cannot save another customer's profile")
    void testSaveMyProfile_RejectsOtherCustomer() {
        assertThrows(UnauthorizedException.class,
                () -> profileService.saveMyProfile(100L, updateRequest(), 200L, "CUSTOMER"));
        verify(profileRepository, never()).save(any(UserProfile.class));
    }

    @Test
    @DisplayName("saveMyPassport - fails clearly when no profile exists yet")
    void testSaveMyPassport_NoProfile() {
        when(profileRepository.findByUserId(100L)).thenReturn(Optional.empty());
        com.flight.profile.dto.PassportUpdateRequest passport = new com.flight.profile.dto.PassportUpdateRequest();
        passport.setPassportNumber("C1234567");

        assertThrows(ResourceNotFoundException.class,
                () -> profileService.saveMyPassport(100L, passport, 100L, "CUSTOMER"));
    }
}
