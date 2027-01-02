package com.umc.product.authentication.adapter.in.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.authentication.adapter.in.web.dto.request.CompleteEmailVerificationRequest;
import com.umc.product.authentication.adapter.in.web.dto.request.ResendEmailVerificationRequest;
import com.umc.product.authentication.adapter.in.web.dto.request.SendEmailVerificationRequest;
import com.umc.product.authentication.adapter.in.web.dto.request.SendPasswordResetVerificationRequest;
import com.umc.product.authentication.adapter.in.web.dto.response.CompleteEmailVerificationResponse;
import com.umc.product.authentication.adapter.in.web.dto.response.SendEmailVerificationResponse;
import com.umc.product.authentication.application.port.in.command.ManageAuthenticationUseCase;
import com.umc.product.authentication.application.port.in.command.OAuthAuthenticationUseCase;
import com.umc.product.authentication.application.port.in.command.dto.ValidateEmailVerificationSessionCommand;
import com.umc.product.authentication.application.port.out.VerifyOAuthTokenPort;
import com.umc.product.global.security.JwtTokenProvider;
import com.umc.product.global.security.annotation.Public;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication | 이메일 인증", description = "이메일 인증 코드를 발송하고 인증합니다.")
public class EmailAuthenticationController {

    private final ManageAuthenticationUseCase manageAuthenticationUseCase;
    private final OAuthAuthenticationUseCase oAuthAuthenticationUseCase;
    private final VerifyOAuthTokenPort verifyOAuthTokenPort;
    private final JwtTokenProvider jwtTokenProvider;

    @Operation(operationId = "EMAIL-001", summary = "6자리 인증코드로 이메일 인증",
        description = """
            이메일로 발송된 인증코드를 통해서 이메일 인증을 완료합니다.

            emailVerificationToken을 발급하며, 해당 토큰을 회원가입 시에 제공해야 합니다.
            """)
    @PostMapping("email-verification/code")
    @Public
    public CompleteEmailVerificationResponse verifyEmailByCode(
        @RequestBody CompleteEmailVerificationRequest request
    ) {
        String emailVerificationToken = manageAuthenticationUseCase
            .validateEmailVerificationSession(
                ValidateEmailVerificationSessionCommand
                    .builder()
                    .sessionId(request.emailVerificationId())
                    .code(request.verificationCode())
                    .build()
            );

        return CompleteEmailVerificationResponse
            .builder()
            .emailVerificationToken(emailVerificationToken)
            .build();
    }

    @Operation(operationId = "EMAIL-002", summary = "이메일 인증 코드 발송",
        description = """
            인증을 요청하는 이메일로 인증 코드를 발송합니다.

            이메일 인증코드는 6자리의 숫자로만 구성되어 있습니다.

            purpose 는 회원가입(REGISTER), 비밀번호 초기화(PASSWORD_RESET), 이메일 변경(CHANGE_EMAIL) 중 하나여야 하며,
            cross-purpose 공격 방어를 위해 세션 단위로 고정됩니다.

            PASSWORD_RESET 은 메일을 보내기 전에 막습니다. 비밀번호 없이 소셜 로그인으로만 가입한 회원은
            409 AUTHENTICATION-0039 로 연동된 로그인 방식을 안내하고, 가입되지 않은 이메일은 404 AUTHENTICATION-0002 로 응답합니다.
            """)
    @PostMapping("email-verification")
    @Public
    public SendEmailVerificationResponse sendEmailVerification(
        @Valid @RequestBody SendEmailVerificationRequest request
    ) {
        Long sessionId = manageAuthenticationUseCase.createEmailVerificationSession(
            request.email(),
            request.purpose()
        );

        return SendEmailVerificationResponse
            .builder()
            .emailVerificationId(sessionId)
            .build();
    }

    @Operation(operationId = "EMAIL-004", summary = "비밀번호 찾기 인증코드 발송",
        description = """
            가입 이름과 이메일이 일치하면 비밀번호 재설정용 6자리 인증코드를 발송합니다.
            이름은 앞뒤 공백을 제거하고 비교합니다. 인증 목적은 PASSWORD_RESET으로 고정됩니다.
            반환된 emailVerificationId와 인증코드를 EMAIL-001에 전달한 뒤 발급된 토큰으로 비밀번호를 변경합니다.

            이름 또는 이메일 불일치는 404 AUTHENTICATION-0002, 소셜 전용 계정은 409 AUTHENTICATION-0039,
            30초 이내 재요청은 429 AUTHENTICATION-0027로 응답합니다.
            """)
    @PostMapping("password/reset/email-verification")
    @Public
    public SendEmailVerificationResponse sendPasswordResetVerification(
        @Valid @RequestBody SendPasswordResetVerificationRequest request
    ) {
        Long sessionId = manageAuthenticationUseCase.createPasswordResetVerificationSession(
            request.name(), request.email());
        return SendEmailVerificationResponse.builder().emailVerificationId(sessionId).build();
    }

    @Operation(operationId = "EMAIL-003", summary = "이메일 인증 코드 재전송",
        description = """
            기존 이메일 인증 세션의 인증 코드를 재발급하고 이메일을 재전송합니다.

            기존 인증 코드는 무효화되며, 만료 시간이 갱신됩니다.
            이미 인증이 완료된 세션에는 재전송할 수 없습니다.
            """)
    @PostMapping("email-verification/resend")
    @Public
    public void resendEmailVerification(
        @RequestBody ResendEmailVerificationRequest request
    ) {
        manageAuthenticationUseCase.resendEmailVerification(request.emailVerificationId());
    }
}
