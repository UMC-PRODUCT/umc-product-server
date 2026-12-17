package com.umc.product.authentication.domain.exception;

import java.util.Collection;
import java.util.stream.Collectors;

import com.umc.product.common.domain.enums.OAuthProvider;
import com.umc.product.global.exception.ClientFacingMessage;

/**
 * 비밀번호 없이 소셜 로그인으로만 가입한 회원이 비밀번호 재설정을 요청했을 때, 들어갈 로그인 방식을 알려준다.
 */
public class PasswordNotSetException extends AuthenticationDomainException implements ClientFacingMessage {

    public PasswordNotSetException(Collection<OAuthProvider> linkedProviders) {
        super(AuthenticationErrorCode.PASSWORD_NOT_SET, messageFor(linkedProviders));
    }

    private static String messageFor(Collection<OAuthProvider> linkedProviders) {
        if (linkedProviders.isEmpty()) {
            return AuthenticationErrorCode.PASSWORD_NOT_SET.getMessage();
        }
        String names = linkedProviders.stream().sorted().distinct()
            .map(PasswordNotSetException::displayName)
            .collect(Collectors.joining(", "));
        return names + " 로그인으로 가입한 계정이라 비밀번호가 없어요. " + names + " 로그인으로 들어가 주세요.";
    }

    private static String displayName(OAuthProvider provider) {
        return switch (provider) {
            case GOOGLE -> "구글";
            case APPLE -> "Apple";
            case KAKAO -> "카카오";
        };
    }
}
