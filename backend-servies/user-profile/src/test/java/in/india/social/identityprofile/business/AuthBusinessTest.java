package in.india.social.identityprofile.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import in.india.social.identityprofile.domain.UserProfile;
import in.india.social.identityprofile.domain.UserRole;
import in.india.social.identityprofile.domain.UserStatus;
import in.india.social.identityprofile.dto.AuthResponse;
import in.india.social.identityprofile.dto.LoginRequest;
import in.india.social.identityprofile.dto.RegisterRequest;
import in.india.social.identityprofile.repository.UserProfileRepository;

@ExtendWith(MockitoExtension.class)
class AuthBusinessTest {
    @Mock
    private UserProfileRepository userProfileRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthBusiness authBusiness;

    @Test
    void registerNormalizesEmailHashesPasswordAndAssignsOnlyUserRole() {
        when(userProfileRepository.existsByEmailNormalized("person@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(userProfileRepository.save(any(UserProfile.class))).thenAnswer(invocation -> {
            UserProfile saved = invocation.getArgument(0);
            saved.setId("profile-id");
            return saved;
        });
        when(jwtService.issue(any(UserProfile.class)))
                .thenReturn(new JwtService.IssuedToken("signed-token", 3600));

        AuthResponse response = authBusiness.register(
                new RegisterRequest("  Priya   Sharma  ", " Person@Example.com ", "password123"));

        ArgumentCaptor<UserProfile> profileCaptor = ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        UserProfile savedProfile = profileCaptor.getValue();
        assertEquals("person@example.com", savedProfile.getEmailNormalized());
        assertEquals("encoded-password", savedProfile.getPasswordHash());
        assertEquals(UserRole.USER, savedProfile.getRole());
        assertEquals(UserStatus.ACTIVE, savedProfile.getStatus());
        assertEquals("Priya Sharma", savedProfile.getDisplayName());
        assertEquals("Priya Sharma", response.user().displayName());
        assertEquals("person@example.com", response.user().email());
        assertEquals("signed-token", response.accessToken());
    }

    @Test
    void loginRejectsIncorrectPasswordWithoutIssuingToken() {
        UserProfile profile = new UserProfile();
        profile.setEmailNormalized("person@example.com");
        profile.setPasswordHash("encoded-password");
        profile.setStatus(UserStatus.ACTIVE);
        when(userProfileRepository.findByEmailNormalized("person@example.com"))
                .thenReturn(Optional.of(profile));
        when(passwordEncoder.matches("wrong-password", "encoded-password")).thenReturn(false);

        assertThrows(
                InvalidCredentialsException.class,
                () -> authBusiness.login(new LoginRequest("PERSON@example.com", "wrong-password")));
    }

    @Test
    void updateDisplayNamePersistsTrimmedNameForExistingProfiles() {
        UserProfile profile = new UserProfile();
        profile.setId("profile-id");
        profile.setHandle("user-123");
        profile.setEmailNormalized("person@example.com");
        profile.setStatus(UserStatus.ACTIVE);
        when(userProfileRepository.findByIdAndStatus("profile-id", UserStatus.ACTIVE))
                .thenReturn(Optional.of(profile));
        when(userProfileRepository.save(profile)).thenReturn(profile);

        var response = authBusiness.updateDisplayName("profile-id", "  Anika   Rao  ");

        assertEquals("Anika Rao", profile.getDisplayName());
        assertEquals("Anika Rao", response.displayName());
        verify(userProfileRepository).save(profile);
    }

    @Test
    void currentProfileDoesNotPresentGeneratedHandleAsARealDisplayName() {
        UserProfile profile = new UserProfile();
        profile.setId("profile-id");
        profile.setHandle("user-d8703952f71d");
        profile.setStatus(UserStatus.ACTIVE);
        when(userProfileRepository.findByIdAndStatus("profile-id", UserStatus.ACTIVE))
                .thenReturn(Optional.of(profile));

        var response = authBusiness.currentUser("profile-id");

        assertNull(response.displayName());
        assertEquals("user-d8703952f71d", response.handle());
    }
}
