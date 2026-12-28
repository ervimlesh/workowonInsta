package in.india.social.identityprofile.business;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import in.india.social.identityprofile.domain.UserProfile;
import in.india.social.identityprofile.domain.UserRole;
import in.india.social.identityprofile.domain.UserStatus;
import in.india.social.identityprofile.dto.AuthResponse;
import in.india.social.identityprofile.dto.LoginRequest;
import in.india.social.identityprofile.dto.RegisterRequest;
import in.india.social.identityprofile.dto.UserProfileResponse;
import in.india.social.identityprofile.repository.UserProfileRepository;

@Service
public class AuthBusiness {
    private final UserProfileRepository userProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthBusiness(
            UserProfileRepository userProfileRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userProfileRepository = userProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userProfileRepository.existsByEmailNormalized(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        Instant now = Instant.now();
        UserProfile user = new UserProfile();
        user.setHandle("user-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        user.setDisplayName(normalizeDisplayName(request.displayName()));
        user.setEmailNormalized(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        UserProfile savedUser;
        try {
            savedUser = userProfileRepository.save(user);
        } catch (DuplicateKeyException exception) {
            if (userProfileRepository.existsByEmailNormalized(email)) {
                throw new EmailAlreadyRegisteredException();
            }
            throw exception;
        }
        return createAuthResponse(savedUser);
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserProfile user = userProfileRepository.findByEmailNormalized(email)
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new InactiveAccountException();
        }
        return createAuthResponse(user);
    }

    public UserProfileResponse currentUser(String userId) {
        UserProfile user = userProfileRepository.findByIdAndStatus(userId, UserStatus.ACTIVE)
                .orElseThrow(PublicUserNotFoundException::new);
        return profileResponse(user);
    }

    public UserProfileResponse updateDisplayName(String userId, String displayName) {
        UserProfile user = userProfileRepository.findByIdAndStatus(userId, UserStatus.ACTIVE)
                .orElseThrow(PublicUserNotFoundException::new);
        user.setDisplayName(normalizeDisplayName(displayName));
        user.setUpdatedAt(Instant.now());
        return profileResponse(userProfileRepository.save(user));
    }

    private AuthResponse createAuthResponse(UserProfile user) {
        JwtService.IssuedToken token = jwtService.issue(user);
        return new AuthResponse(token.value(), "Bearer", token.expiresIn(), profileResponse(user));
    }

    private UserProfileResponse profileResponse(UserProfile user) {
        return new UserProfileResponse(
                user.getId(),
                user.getEmailNormalized(),
                ProfileNameResolver.displayName(user),
                user.getHandle(),
                user.getRole());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeDisplayName(String displayName) {
        return displayName.trim().replaceAll("\\s+", " ");
    }

}
