package com.example.adplatform;

import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.AuthThrottleService;
import com.example.adplatform.service.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AuthAndAdminHardeningTest {
    @Autowired MockMvc mockMvc;
    @Autowired AuthService authService;
    @Autowired IdentityService identityService;
    @Autowired AuthThrottleService throttleService;
    @Autowired MemberRepository memberRepository;

    @Test
    void referencedBuiltInMembersCannotBeDeleted() throws Exception {
        String admin = authService.login("admin", "123456").getToken();
        mockMvc.perform(delete("/api/admin/members/2").header("X-Token", admin))
            .andExpect(status().isConflict());
        assertThat(memberRepository.findById(2L)).isPresent();

        mockMvc.perform(delete("/api/admin/members/3").header("X-Token", admin))
            .andExpect(status().isConflict());
        assertThat(memberRepository.findById(3L)).isPresent();
    }

    @Test
    void platformLoginLocksAfterFiveFailures() throws Exception {
        String username = "locked-admin-" + UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"" + username + "\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"wrong\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"));
    }

    @Test
    void consumerLoginLocksAfterFiveFailures() throws Exception {
        String username = "locked-consumer-" + UUID.randomUUID();
        identityService.register(username, "RightPass123");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/identity/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"" + username + "\",\"password\":\"wrong\"}"))
                .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/identity/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"RightPass123\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"));
    }

    @Test
    void registrationLimitIsEnforcedPerIp() {
        String ip = "198.51.100." + (Math.abs(UUID.randomUUID().hashCode()) % 200 + 1);
        for (int i = 0; i < 100; i++) {
            assertThat(throttleService.tryAcquireRegistration(ip)).isTrue();
        }
        assertThat(throttleService.tryAcquireRegistration(ip)).isFalse();
        assertThat(throttleService.registrationRetryAfterSeconds(ip)).isPositive();
    }

    @Test
    void oversizedConsumerCredentialsAreRejected() throws Exception {
        String longUser = "u".repeat(65);
        mockMvc.perform(post("/api/identity/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + longUser + "\",\"password\":\"RightPass123\"}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/identity/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"p-" + UUID.randomUUID() + "\",\"password\":\""
                    + "x".repeat(73) + "\"}"))
            .andExpect(status().isBadRequest());
    }
}
