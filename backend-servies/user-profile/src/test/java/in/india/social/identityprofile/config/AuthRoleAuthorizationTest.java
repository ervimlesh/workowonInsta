package in.india.social.identityprofile.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import in.india.social.identityprofile.domain.UserRole;

@SpringBootTest(properties = {
        "app.jwt.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "spring.data.mongodb.auto-index-creation=false"
})
@AutoConfigureMockMvc
@Import(AuthRoleAuthorizationTest.ProbeController.class)
class AuthRoleAuthorizationTest {
    private static final String API_BASE = "/api/v1/identity-profile";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Test
    void userCanOnlyAccessUserRoutes() throws Exception {
        mockMvc.perform(get(API_BASE + "/user/authorization-probe")
                        .header("Authorization", bearerToken(UserRole.USER)))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_BASE + "/admin/authorization-probe")
                        .header("Authorization", bearerToken(UserRole.USER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_BASE + "/superadmin/authorization-probe")
                        .header("Authorization", bearerToken(UserRole.USER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotAccessSuperadminRoutes() throws Exception {
        mockMvc.perform(get(API_BASE + "/admin/authorization-probe")
                        .header("Authorization", bearerToken(UserRole.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_BASE + "/superadmin/authorization-probe")
                        .header("Authorization", bearerToken(UserRole.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void superadminCanAccessAllRoleRoutes() throws Exception {
        String token = bearerToken(UserRole.SUPERADMIN);
        mockMvc.perform(get(API_BASE + "/user/authorization-probe").header("Authorization", token))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_BASE + "/admin/authorization-probe").header("Authorization", token))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_BASE + "/superadmin/authorization-probe").header("Authorization", token))
                .andExpect(status().isOk());
    }

    private String bearerToken(UserRole role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("india-first-social")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .subject("test@example.com")
                .claim("userId", "test-user")
                .claim("handle", "test-user")
                .claim("roles", List.of(role.name()))
                .build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
    }

    @RestController
    static class ProbeController {
        @GetMapping(API_BASE + "/user/authorization-probe")
        String user() {
            return "user";
        }

        @GetMapping(API_BASE + "/admin/authorization-probe")
        String admin() {
            return "admin";
        }

        @GetMapping(API_BASE + "/superadmin/authorization-probe")
        String superadmin() {
            return "superadmin";
        }
    }
}
