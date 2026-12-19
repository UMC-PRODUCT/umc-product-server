package com.umc.product.authentication.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.umc.product.authentication.application.port.out.LoadEmailVerificationPort;
import com.umc.product.authentication.application.port.out.SaveMemberOAuthPort;
import com.umc.product.authentication.domain.EmailVerification;
import com.umc.product.authentication.domain.EmailVerificationPurpose;
import com.umc.product.authentication.domain.MemberOAuth;
import com.umc.product.common.domain.enums.OAuthProvider;
import com.umc.product.member.application.port.in.query.GetMemberCredentialUseCase;
import com.umc.product.member.application.port.out.SaveMemberPort;
import com.umc.product.member.domain.Member;
import com.umc.product.support.IntegrationTestSupport;
import com.umc.product.support.fixture.SchoolFixture;

@TestPropertySource(properties = "app.api-rate-limit.enabled=false")
class PasswordResetEmailVerificationIntegrationTest extends IntegrationTestSupport {

    @Autowired
    SchoolFixture schoolFixture;

    @Autowired
    SaveMemberPort saveMemberPort;

    @Autowired
    SaveMemberOAuthPort saveMemberOAuthPort;

    @Autowired
    LoadEmailVerificationPort loadEmailVerificationPort;

    @Autowired
    GetMemberCredentialUseCase getMemberCredentialUseCase;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void 이름과_이메일이_일치하면_기존_코드_확인과_비밀번호_변경까지_진행할_수_있다() throws Exception {
        // given
        String email = "local@example.org";
        Member member = Member.create("김회원", "회원", email, schoolFixture.학교("인증대학교").getId(), null);
        member.registerCredential("{noop}OldPass123!");
        saveMemberPort.save(member);
        given(jwtTokenProvider.createEmailVerificationToken(email, EmailVerificationPurpose.PASSWORD_RESET))
            .willReturn("test-reset-token");
        given(jwtTokenProvider.parseEmailVerificationToken("test-reset-token", EmailVerificationPurpose.PASSWORD_RESET))
            .willReturn(email);

        // when
        String response = requestWithName(" 김회원 ", email).andExpect(status().isOk())
            .andExpect(jsonPath("$.result.emailVerificationId").exists())
            .andReturn().getResponse().getContentAsString();

        // then
        long id = objectMapper.readTree(response).path("result").path("emailVerificationId").asLong();
        EmailVerification session = loadEmailVerificationPort.getById(id);
        assertThat(session.getPurpose()).isEqualTo(EmailVerificationPurpose.PASSWORD_RESET);
        assertThat(session.getEmail()).isEqualTo(email);
        requestWithName("김회원", email).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0027"));

        String verified = mockMvc.perform(post("/api/v1/auth/email-verification/code")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("emailVerificationId", id,
                    "verificationCode", session.getCode()))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(verified).path("result").path("emailVerificationToken").asText();
        assertThat(token).isEqualTo("test-reset-token");
        mockMvc.perform(patch("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("emailVerificationToken", token,
                    "newPassword", "NewPass123!"))))
            .andExpect(status().isOk());
        String hash = getMemberCredentialUseCase.findCredentialByEmail(email).orElseThrow().passwordHash();
        assertThat(passwordEncoder.matches("NewPass123!", hash)).isTrue();
    }

    @Test
    void 다른_이름과_미가입_이메일은_같은_오류로_거절하고_발송하지_않는다() throws Exception {
        // given
        String email = "wrong@example.org";
        Member member = Member.create("김회원", "회원", email, schoolFixture.학교("검증대학교").getId(), null);
        member.registerCredential("{noop}OldPass123!");
        saveMemberPort.save(member);

        // when & then
        requestWithName("회원", email).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0002"));
        requestWithName("김회원", "unknown@example.org").andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0002"));
        assertThat(loadEmailVerificationPort.findLatestSentByEmail(email)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"'   ',valid@example.org", "김회원,invalid"})
    void 이름이_비거나_이메일이_잘못되면_요청을_거절한다(String name, String email) throws Exception {
        // when & then
        requestWithName(name, email).andExpect(status().isBadRequest());
    }

    @Test
    void 소셜로만_가입한_회원은_연동된_로그인_방식을_안내받는다() throws Exception {
        // given
        Long schoolId = schoolFixture.학교("소셜대학교").getId();
        Member member = saveMemberPort.save(Member.create("김소셜", "소셜", "social@example.org", schoolId, null));
        saveMemberOAuthPort.save(MemberOAuth.builder().memberId(member.getId())
            .provider(OAuthProvider.KAKAO).providerId("test-kakao").build());
        saveMemberOAuthPort.save(MemberOAuth.builder().memberId(member.getId())
            .provider(OAuthProvider.GOOGLE).providerId("test-google").build());

        // when & then
        requestWithName("다른사람", member.getEmail()).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0002"));
        requestWithName("김소셜", member.getEmail()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0039"));
        requestPasswordReset("social@example.org").andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0039"))
            .andExpect(jsonPath("$.message").value(
                "구글, 카카오 로그인으로 가입한 계정이라 비밀번호가 없어요. 구글, 카카오 로그인으로 들어가 주세요."));
    }

    @Test
    void 가입하지_않은_이메일은_계정이_없다고_안내받는다() throws Exception {
        requestPasswordReset("nobody@example.org").andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION-0002"));
    }

    private ResultActions requestWithName(String name, String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/password/reset/email-verification")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(Map.of("name", name, "email", email))));
    }

    private ResultActions requestPasswordReset(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/email-verification").contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(Map.of("email", email, "purpose", "PASSWORD_RESET"))));
    }
}
