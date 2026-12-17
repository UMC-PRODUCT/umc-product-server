package com.umc.product.recruiting.application.service.command;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.domain.exception.FormDomainException;
import com.umc.product.form.domain.exception.FormErrorCode;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@ExtendWith(MockitoExtension.class)
@DisplayName("지원서 form 응답 쓰기")
class RecruitingApplicationFormResponseWriterTest {

    private static final RecruitingApplicationQuestionScopeInfo SCOPE =
        new RecruitingApplicationQuestionScopeInfo(Set.of(1L), Set.of(1L));

    @Mock
    ManageFormResponseUseCase manageFormResponseUseCase;

    @InjectMocks
    RecruitingApplicationFormResponseWriter writer;

    @Test
    @DisplayName("판정 뒤 form이 닫혀 FORM_NOT_PUBLISHED가 나오면 모집 마감 오류로 바꾼다")
    void closedFormIsNoticeClosed() {
        // given
        FormDomainException closed = new FormDomainException(FormErrorCode.FORM_NOT_PUBLISHED);
        willThrow(closed).given(manageFormResponseUseCase).updateDraft(any());
        given(manageFormResponseUseCase.createDraft(any())).willThrow(closed);

        // when & then
        assertThatThrownBy(() -> writer.submit(10L, 20L, List.of(), SCOPE, "127.0.0.1"))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
        assertThatThrownBy(() -> writer.createDraft(30L, 20L))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
    }

    @Test
    @DisplayName("그 밖의 form 오류는 그대로 던진다")
    void otherFormErrorPassesThrough() {
        // given
        given(manageFormResponseUseCase.createDraft(any()))
            .willThrow(new FormDomainException(FormErrorCode.INVALID_VOTE_SELECTION));

        // when & then
        assertThatThrownBy(() -> writer.createDraft(30L, 20L))
            .isInstanceOf(FormDomainException.class)
            .extracting("baseCode")
            .isEqualTo(FormErrorCode.INVALID_VOTE_SELECTION);
    }
}
