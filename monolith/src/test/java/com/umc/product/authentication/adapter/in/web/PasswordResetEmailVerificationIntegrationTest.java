package com.umc.product.authentication.adapter.in.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.umc.product.authentication.application.port.out.SaveMemberOAuthPort;
import com.umc.product.authentication.domain.MemberOAuth;
import com.umc.product.common.domain.enums.OAuthProvider;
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

    private ResultActions requestPasswordReset(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/email-verification").contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(Map.of("email", email, "purpose", "PASSWORD_RESET"))));
    }
}
