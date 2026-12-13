package com.umc.product.feedback.application.service.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerInfo;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.feedback.application.port.in.query.dto.UserFeedbackTemplateInfo;
import com.umc.product.feedback.application.port.out.LoadUserFeedbackTemplatePort;
import com.umc.product.feedback.domain.UserFeedbackTemplate;
import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.form.application.port.in.query.dto.FormResponseInfo;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;
import com.umc.product.form.domain.enums.FormResponseStatus;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

@ExtendWith(MockitoExtension.class)
class UserFeedbackTemplateQueryServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long GISU_ID = 11L;
    private static final Long FORM_ID = 201L;
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Spy
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    @Mock
    LoadUserFeedbackTemplatePort loadUserFeedbackTemplatePort;
    @Mock
    GetGisuUseCase getGisuUseCase;
    @Mock
    GetChallengerUseCase getChallengerUseCase;
    @Mock
    GetChallengerRoleUseCase getChallengerRoleUseCase;
    @Mock
    GetFormUseCase getFormUseCase;
    @Mock
    GetFormResponseUseCase getFormResponseUseCase;

    @InjectMocks
    UserFeedbackTemplateQueryService sut;

    @Test
    @DisplayName("해당 폼에 제출한 이력이 없으면 템플릿과 폼을 반환한다")
    void 미제출이면_폼을_반환한다() {
        // Given
        UserFeedbackContext context = UserFeedbackContext.APPLICATION_SUBMITTED;
        givenTemplate(context, UserFeedbackTargetType.NEW_CHALLENGER);
        FormWithStructureInfo form = FormWithStructureInfo.builder()
            .formId(FORM_ID).title("사용자 조사").sections(List.of()).build();
        given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(form);

        // When
        UserFeedbackTemplateInfo result = sut.findTemplate(MEMBER_ID, context).orElseThrow();

        // Then
        assertThat(result.form()).isSameAs(form);
        assertThat(result.templateId()).isEqualTo(101L);
        assertThat(result.context()).isEqualTo(context);
        then(getFormResponseUseCase).should().findSubmittedByFormIdAndRespondentMemberId(FORM_ID, MEMBER_ID);
        then(getFormResponseUseCase).shouldHaveNoMoreInteractions();
    }

    @Test
    @DisplayName("해당 폼에 제출 완료한 사용자는 빈 결과를 반환하고 폼을 조회하지 않는다")
    void 제출했으면_폼을_반환하지_않는다() {
        // Given
        UserFeedbackContext context = UserFeedbackContext.APPLICATION_SUBMITTED;
        givenTemplate(context, UserFeedbackTargetType.NEW_CHALLENGER);
        given(getFormResponseUseCase.findSubmittedByFormIdAndRespondentMemberId(FORM_ID, MEMBER_ID))
            .willReturn(Optional.of(FormResponseInfo.builder()
                .formId(FORM_ID).respondentMemberId(MEMBER_ID).status(FormResponseStatus.SUBMITTED).build()));

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, context);

        // Then
        assertThat(result).isEmpty();
        then(getFormUseCase).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = UserFeedbackTargetType.class, names = {"NEW_CHALLENGER", "EXPERIENCED_CHALLENGER", "ADMIN"})
    @DisplayName("대상별 전용 템플릿을 공통 및 전체 템플릿보다 우선 선택한다")
    void 전용_템플릿을_우선_반환한다(UserFeedbackTargetType targetType) {
        // Given
        UserFeedbackContext context = targetType == UserFeedbackTargetType.ADMIN
            ? UserFeedbackContext.APPLICATION_MONITORING : UserFeedbackContext.APPLICATION_SUBMITTED;
        givenRequester(targetType);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType))
            .willReturn(Optional.of(UserFeedbackTemplate.create(context, targetType, FORM_ID)));
        given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(FormWithStructureInfo.builder()
            .formId(FORM_ID).sections(List.of()).build());

        // When
        UserFeedbackTemplateInfo result = sut.findTemplate(MEMBER_ID, context).orElseThrow();

        // Then
        assertThat(result.targetType()).isEqualTo(targetType);
        assertThat(result.form().formId()).isEqualTo(FORM_ID);
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(context, targetType);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
    }

    @Test
    @DisplayName("활성 기수가 없으면 템플릿과 제출 이력을 조회하지 않는다")
    void 활성_기수가_없으면_빈_결과를_반환한다() {
        // Given
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.empty());

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, UserFeedbackContext.APPLICATION_SUBMITTED);

        // Then
        assertThat(result).isEmpty();
        then(loadUserFeedbackTemplatePort).shouldHaveNoInteractions();
        then(getFormResponseUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("활성 템플릿이 없으면 제출 이력을 조회하지 않고 빈 결과를 반환한다")
    void 활성_템플릿이_없으면_빈_결과를_반환한다() {
        // Given
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, UserFeedbackContext.APPLICATION_SUBMITTED);

        // Then
        assertThat(result).isEmpty();
        then(getFormResponseUseCase).shouldHaveNoInteractions();
        then(getFormUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("현재 기수 챌린저가 아니면 챌린저 대상 설문을 반환하지 않는다")
    void 대상_사용자가_아니면_빈_결과를_반환한다() {
        // Given
        UserFeedbackContext context = UserFeedbackContext.APPLICATION_SUBMITTED;
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));
        given(getChallengerUseCase.getAllByMemberId(MEMBER_ID)).willReturn(List.of());

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, context);

        // Then
        assertThat(result).isEmpty();
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(context, UserFeedbackTargetType.ALL);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
        then(getFormResponseUseCase).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @CsvSource({
        "NEW_CHALLENGER, false",
        "EXPERIENCED_CHALLENGER, false",
        "NEW_CHALLENGER, true",
        "EXPERIENCED_CHALLENGER, true"
    })
    @DisplayName("전용 템플릿이 없거나 공개 전이면 챌린저 공통 템플릿을 반환한다")
    void 노출할_전용_템플릿이_없으면_공통_템플릿을_반환한다(UserFeedbackTargetType targetType, boolean scheduled) {
        // Given
        UserFeedbackContext context = UserFeedbackContext.APPLICATION_SUBMITTED;
        givenRequester(targetType);
        UserFeedbackTemplate common = UserFeedbackTemplate.create(context, UserFeedbackTargetType.CHALLENGER, FORM_ID);
        ReflectionTestUtils.setField(common, "id", 102L);
        if (scheduled) {
            UserFeedbackTemplate template = UserFeedbackTemplate.create(context, targetType, 202L);
            ReflectionTestUtils.setField(template, "publishAt", NOW.plusSeconds(1));
            given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType))
                .willReturn(Optional.of(template));
        }
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, UserFeedbackTargetType.CHALLENGER))
            .willReturn(Optional.of(common));
        given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(FormWithStructureInfo.builder()
            .formId(FORM_ID).sections(List.of()).build());

        // When
        UserFeedbackTemplateInfo result = sut.findTemplate(MEMBER_ID, context).orElseThrow();

        // Then
        assertThat(result.templateId()).isEqualTo(102L);
        assertThat(result.targetType()).isEqualTo(UserFeedbackTargetType.CHALLENGER);
        assertThat(result.form().formId()).isEqualTo(FORM_ID);
        then(getFormResponseUseCase).should().findSubmittedByFormIdAndRespondentMemberId(FORM_ID, MEMBER_ID);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    @DisplayName("예약된 매칭 설문은 공개 시작 시각부터 반환한다")
    void 예약된_매칭_설문은_공개_시각부터_반환한다(long publishOffsetSeconds) {
        // Given
        UserFeedbackContext context = UserFeedbackContext.MATCHING_COMPLETED;
        UserFeedbackTargetType targetType = UserFeedbackTargetType.ALL;
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));
        UserFeedbackTemplate template = UserFeedbackTemplate.create(context, targetType, FORM_ID);
        ReflectionTestUtils.setField(template, "publishAt", NOW.plusSeconds(publishOffsetSeconds));
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType))
            .willReturn(Optional.of(template));
        boolean visible = publishOffsetSeconds <= 0;
        if (visible) {
            given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(FormWithStructureInfo.builder()
                .formId(FORM_ID).sections(List.of()).build());
        }

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, context);

        // Then
        assertThat(result.isPresent()).isEqualTo(visible);
        if (!visible) {
            then(getFormResponseUseCase).shouldHaveNoInteractions();
            then(getFormUseCase).shouldHaveNoInteractions();
        }
    }

    @ParameterizedTest
    @EnumSource(value = UserFeedbackTargetType.class, names = {"NEW_CHALLENGER", "EXPERIENCED_CHALLENGER"})
    @DisplayName("공통 폼에 이미 제출했으면 신규·기존 챌린저 모두 빈 결과를 반환한다")
    void 공통_폼에_제출했으면_빈_결과를_반환한다(UserFeedbackTargetType targetType) {
        // Given
        givenRequester(targetType);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(
            UserFeedbackContext.APPLICATION_SUBMITTED, UserFeedbackTargetType.CHALLENGER))
            .willReturn(Optional.of(UserFeedbackTemplate.create(
                UserFeedbackContext.APPLICATION_SUBMITTED, UserFeedbackTargetType.CHALLENGER, FORM_ID)));
        given(getFormResponseUseCase.findSubmittedByFormIdAndRespondentMemberId(FORM_ID, MEMBER_ID))
            .willReturn(Optional.of(FormResponseInfo.builder()
                .formId(FORM_ID).respondentMemberId(MEMBER_ID).status(FormResponseStatus.SUBMITTED).build()));

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, UserFeedbackContext.APPLICATION_SUBMITTED);

        // Then
        assertThat(result).isEmpty();
        then(getFormUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("요청한 컨텍스트에 등록된 설문이 없으면 다른 컨텍스트를 조회하지 않는다")
    void 요청한_컨텍스트의_설문이_없으면_빈_결과를_반환한다() {
        // Given
        UserFeedbackContext context = UserFeedbackContext.APPLICATION_MONITORING;
        givenRequester(UserFeedbackTargetType.ADMIN);

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, context);

        // Then
        assertThat(result).isEmpty();
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(context, UserFeedbackTargetType.ADMIN);
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(context, UserFeedbackTargetType.ALL);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
        then(getFormResponseUseCase).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @CsvSource({
        "APPLICATION_SUBMITTED, NEW_CHALLENGER",
        "APPLICATION_SUBMITTED, EXPERIENCED_CHALLENGER"
    })
    @DisplayName("운영진이 현재 기수 챌린저를 겸하면 챌린저 설문과 운영진 설문을 각각 제공한다")
    void 운영진_챌린저_겸임자는_각_설문을_받는다(UserFeedbackContext context, UserFeedbackTargetType targetType) {
        // Given
        givenRequester(targetType);
        given(getChallengerRoleUseCase.isCentralMemberInGisu(MEMBER_ID, GISU_ID)).willReturn(true);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, UserFeedbackTargetType.CHALLENGER))
            .willReturn(Optional.of(UserFeedbackTemplate.create(context, UserFeedbackTargetType.CHALLENGER, FORM_ID)));
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(
            UserFeedbackContext.APPLICATION_MONITORING, UserFeedbackTargetType.ADMIN))
            .willReturn(Optional.of(UserFeedbackTemplate.create(
                UserFeedbackContext.APPLICATION_MONITORING, UserFeedbackTargetType.ADMIN, 202L)));
        given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(FormWithStructureInfo.builder()
            .formId(FORM_ID).sections(List.of()).build());
        given(getFormUseCase.getFormWithStructure(202L)).willReturn(FormWithStructureInfo.builder()
            .formId(202L).sections(List.of()).build());

        // When
        UserFeedbackTemplateInfo challengerSurvey = sut.findTemplate(MEMBER_ID, context).orElseThrow();
        UserFeedbackTemplateInfo adminSurvey = sut.findTemplate(MEMBER_ID, UserFeedbackContext.APPLICATION_MONITORING)
            .orElseThrow();

        // Then
        assertThat(challengerSurvey.context()).isEqualTo(context);
        assertThat(challengerSurvey.targetType()).isEqualTo(UserFeedbackTargetType.CHALLENGER);
        assertThat(challengerSurvey.form().formId()).isEqualTo(FORM_ID);
        assertThat(adminSurvey.targetType()).isEqualTo(UserFeedbackTargetType.ADMIN);
        assertThat(adminSurvey.form().formId()).isEqualTo(202L);
    }

    @Test
    @DisplayName("운영진이 아닌 챌린저에게는 운영진 설문을 제공하지 않는다")
    void 일반_챌린저에게_운영진_설문을_제공하지_않는다() {
        // Given
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, UserFeedbackContext.APPLICATION_MONITORING);

        // Then
        assertThat(result).isEmpty();
        then(getChallengerRoleUseCase).should().isCentralMemberInGisu(MEMBER_ID, GISU_ID);
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(
            UserFeedbackContext.APPLICATION_MONITORING, UserFeedbackTargetType.ALL);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("같은 매칭 완료 시점에 운영진이면 전용 설문을 받고 그 외 사용자는 전체 설문을 받는다")
    void 매칭_완료에서_등록된_대상에_맞는_설문을_반환한다(boolean admin) {
        // Given
        UserFeedbackContext context = UserFeedbackContext.MATCHING_COMPLETED;
        UserFeedbackTargetType expectedTarget = admin ? UserFeedbackTargetType.ADMIN : UserFeedbackTargetType.ALL;
        Long expectedFormId = admin ? 202L : FORM_ID;
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));
        given(getChallengerRoleUseCase.isCentralMemberInGisu(MEMBER_ID, GISU_ID)).willReturn(admin);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, expectedTarget))
            .willReturn(Optional.of(UserFeedbackTemplate.create(context, expectedTarget, expectedFormId)));
        given(getFormUseCase.getFormWithStructure(expectedFormId)).willReturn(FormWithStructureInfo.builder()
            .formId(expectedFormId).sections(List.of()).build());

        // When
        UserFeedbackTemplateInfo result = sut.findTemplate(MEMBER_ID, context).orElseThrow();

        // Then
        assertThat(result.targetType()).isEqualTo(expectedTarget);
        assertThat(result.form().formId()).isEqualTo(expectedFormId);
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(context, expectedTarget);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @CsvSource({"10, EXPERIENCED_CHALLENGER", "11, NEW_CHALLENGER"})
    @DisplayName("다른 기수 이력이 없는 기획 챌린저를 10기에만 기존 챌린저 대상으로 분류한다")
    void 기획_챌린저의_10기_분류_예외를_유지한다(long generation, UserFeedbackTargetType expectedTarget) {
        // Given
        UserFeedbackContext context = UserFeedbackContext.MATCHING_COMPLETED;
        Long expectedFormId = expectedTarget == UserFeedbackTargetType.EXPERIENCED_CHALLENGER ? 202L : FORM_ID;
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, generation, null, null, true)));
        given(getChallengerUseCase.getAllByMemberId(MEMBER_ID)).willReturn(List.of(
            ChallengerInfo.builder().gisuId(GISU_ID).part(ChallengerPart.PLAN).build()));
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, expectedTarget))
            .willReturn(Optional.of(UserFeedbackTemplate.create(context, expectedTarget, expectedFormId)));
        given(getFormUseCase.getFormWithStructure(expectedFormId)).willReturn(FormWithStructureInfo.builder()
            .formId(expectedFormId).sections(List.of()).build());

        // When
        UserFeedbackTemplateInfo result = sut.findTemplate(MEMBER_ID, context).orElseThrow();

        // Then
        assertThat(result.targetType()).isEqualTo(expectedTarget);
        assertThat(result.form().formId()).isEqualTo(expectedFormId);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("매칭 설문은 ALL 템플릿을 제공하고 이미 제출했으면 제외한다")
    void 매칭_설문은_제출_여부로_판별한다(boolean submitted) {
        // Given
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(
            UserFeedbackContext.MATCHING_COMPLETED, UserFeedbackTargetType.ALL))
            .willReturn(Optional.of(UserFeedbackTemplate.create(
                UserFeedbackContext.MATCHING_COMPLETED, UserFeedbackTargetType.ALL, FORM_ID)));
        if (submitted) {
            given(getFormResponseUseCase.findSubmittedByFormIdAndRespondentMemberId(FORM_ID, MEMBER_ID))
                .willReturn(Optional.of(FormResponseInfo.builder()
                    .formId(FORM_ID).respondentMemberId(MEMBER_ID).status(FormResponseStatus.SUBMITTED).build()));
        } else {
            given(getFormUseCase.getFormWithStructure(FORM_ID)).willReturn(FormWithStructureInfo.builder()
                .formId(FORM_ID).sections(List.of()).build());
        }

        // When
        Optional<UserFeedbackTemplateInfo> result = sut.findTemplate(MEMBER_ID, UserFeedbackContext.MATCHING_COMPLETED);

        // Then
        if (submitted) {
            assertThat(result).isEmpty();
            then(getFormUseCase).shouldHaveNoInteractions();
        } else {
            assertThat(result).isPresent();
            assertThat(result.orElseThrow().targetType()).isEqualTo(UserFeedbackTargetType.ALL);
            assertThat(result.orElseThrow().form().formId()).isEqualTo(FORM_ID);
        }
        then(loadUserFeedbackTemplatePort).should().findByContextAndTargetType(
            UserFeedbackContext.MATCHING_COMPLETED, UserFeedbackTargetType.ALL);
        then(loadUserFeedbackTemplatePort).shouldHaveNoMoreInteractions();
    }

    private void givenTemplate(UserFeedbackContext context, UserFeedbackTargetType targetType) {
        givenRequester(targetType);
        UserFeedbackTemplate template = UserFeedbackTemplate.create(context, targetType, FORM_ID);
        ReflectionTestUtils.setField(template, "id", 101L);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType))
            .willReturn(Optional.of(template));
    }

    private void givenRequester(UserFeedbackTargetType targetType) {
        given(getGisuUseCase.findActiveGisu()).willReturn(Optional.of(new GisuInfo(GISU_ID, 11L, null, null, true)));
        if (targetType == UserFeedbackTargetType.ADMIN) {
            given(getChallengerRoleUseCase.isCentralMemberInGisu(MEMBER_ID, GISU_ID)).willReturn(true);
            return;
        }
        ChallengerInfo current = ChallengerInfo.builder().gisuId(GISU_ID).part(ChallengerPart.SPRINGBOOT).build();
        List<ChallengerInfo> history = targetType == UserFeedbackTargetType.EXPERIENCED_CHALLENGER
            ? List.of(current, ChallengerInfo.builder().gisuId(9L).build()) : List.of(current);
        given(getChallengerUseCase.getAllByMemberId(MEMBER_ID)).willReturn(history);
    }
}
