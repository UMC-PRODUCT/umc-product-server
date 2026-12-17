package com.umc.product.feedback.application.service.query;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerInfo;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.feedback.application.port.in.query.GetUserFeedbackTemplateUseCase;
import com.umc.product.feedback.application.port.in.query.dto.UserFeedbackTemplateInfo;
import com.umc.product.feedback.application.port.out.LoadUserFeedbackTemplatePort;
import com.umc.product.feedback.domain.UserFeedbackTemplate;
import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

import lombok.RequiredArgsConstructor;

/**
 * 사용자 피드백 템플릿 조회
 * <p>
 * 사용자 역할과 현재 기수 챌린저 이력으로 대상 판별 후 context + targetType으로 조회
 * 현재 기수 중앙 운영진과 SUPER_ADMIN은 ADMIN 우선, 공개된 ADMIN 설문이 없으면 챌린저 이력 확인
 * 신규·기존 챌린저 전용 → 챌린저 공통 → 전체 사용자 순으로 조회
 * 활성 상태이고 공개 시작 시각이 없거나 시작 시각에 도달한 템플릿 노출
 * 선택한 폼에 이미 제출했으면 빈 결과, 미제출이면 템플릿과 폼 구조 반환
 * <p>
 * <b>10기 한정 분류 예외:</b> 기획-디자인 매칭 경험을 반영하여 10기 신규 PM은 EXPERIENCED_CHALLENGER로 분류합니다.
 * 11기를 포함한 다른 기수에는 이 예외를 적용하지 않습니다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserFeedbackTemplateQueryService implements GetUserFeedbackTemplateUseCase {

    private final LoadUserFeedbackTemplatePort loadUserFeedbackTemplatePort;
    private final Clock clock;

    // Cross-domain
    private final GetGisuUseCase getGisuUseCase;
    private final GetChallengerUseCase getChallengerUseCase;
    private final GetChallengerRoleUseCase getChallengerRoleUseCase;
    private final GetFormUseCase getFormUseCase;
    private final GetFormResponseUseCase getFormResponseUseCase;

    @Override
    public Optional<UserFeedbackTemplateInfo> findTemplate(Long requesterMemberId, UserFeedbackContext context) {
        return getGisuUseCase.findActiveGisu()
            .flatMap(gisu -> selectVisibleTemplate(context, requesterMemberId, gisu))
            .filter(template -> getFormResponseUseCase
                .findSubmittedByFormIdAndRespondentMemberId(template.getFormId(), requesterMemberId)
                .isEmpty())
            .map(template -> UserFeedbackTemplateInfo.builder()
                .templateId(template.getId())
                .context(template.getContext())
                .targetType(template.getTargetType())
                .form(getFormUseCase.getFormWithStructure(template.getFormId()))
                .build());
    }

    private Optional<UserFeedbackTemplate> selectVisibleTemplate(
        UserFeedbackContext context,
        Long memberId,
        GisuInfo gisu
    ) {
        Instant now = clock.instant();
        UserFeedbackTargetType targetType = resolveTargetType(memberId, gisu.gisuId(), gisu.generation())
            .orElse(UserFeedbackTargetType.ALL);
        Optional<UserFeedbackTemplate> template = findVisibleTemplate(context, targetType, now);
        if (template.isPresent() || targetType == UserFeedbackTargetType.ALL) {
            return template;
        }

        // 공개된 운영진용 설문이 없으면 챌린저 겸임 여부 확인
        if (targetType == UserFeedbackTargetType.ADMIN) {
            template = resolveChallengerTargetType(memberId, gisu.gisuId(), gisu.generation())
                .flatMap(challengerTarget -> findVisibleTemplate(context, challengerTarget, now));
        }

        // 해당하는 대상별 설문이 없으면 전체 대상 설문 조회
        return template.or(() -> findVisibleTemplate(context, UserFeedbackTargetType.ALL, now));
    }

    private Optional<UserFeedbackTemplate> findVisibleTemplate(
        UserFeedbackContext context,
        UserFeedbackTargetType targetType,
        Instant now
    ) {
        Optional<UserFeedbackTemplate> template = loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType)
            .filter(candidate -> candidate.isVisibleAt(now));
        if (targetType != UserFeedbackTargetType.NEW_CHALLENGER
            && targetType != UserFeedbackTargetType.EXPERIENCED_CHALLENGER) {
            return template;
        }

        // 전용 설문이 없거나 예약 공개 전이면 같은 시점의 챌린저 공통 설문 조회
        return template.or(() -> loadUserFeedbackTemplatePort.findByContextAndTargetType(
            context, UserFeedbackTargetType.CHALLENGER).filter(candidate -> candidate.isVisibleAt(now)));
    }

    private Optional<UserFeedbackTargetType> resolveTargetType(Long memberId, Long activeGisuId, Long generation) {
        if (getChallengerRoleUseCase.isCentralMemberInGisu(memberId, activeGisuId)) {
            return Optional.of(UserFeedbackTargetType.ADMIN);
        }
        return resolveChallengerTargetType(memberId, activeGisuId, generation);
    }

    private Optional<UserFeedbackTargetType> resolveChallengerTargetType(Long memberId, Long activeGisuId, Long generation) {
        List<ChallengerInfo> allHistory = getChallengerUseCase.getAllByMemberId(memberId);

        boolean isActiveChallenger = allHistory.stream()
            .anyMatch(c -> c.gisuId().equals(activeGisuId));
        if (!isActiveChallenger) {
            return Optional.empty();
        }

        boolean hasPreviousGisu = allHistory.stream()
            .anyMatch(c -> !c.gisuId().equals(activeGisuId));
        if (hasPreviousGisu) {
            return Optional.of(UserFeedbackTargetType.EXPERIENCED_CHALLENGER);
        }

        // 10기 한정: 기획-디자인 매칭을 경험한 PM은 챌린저 이력이 이번 기수 하나뿐이더라도 EXPERIENCED_CHALLENGER
        if (Long.valueOf(10).equals(generation)) {
            boolean isPm = allHistory.stream()
                .filter(c -> c.gisuId().equals(activeGisuId))
                .anyMatch(c -> c.part() == ChallengerPart.PLAN);
            if (isPm) {
                return Optional.of(UserFeedbackTargetType.EXPERIENCED_CHALLENGER);
            }
        }

        return Optional.of(UserFeedbackTargetType.NEW_CHALLENGER);
    }
}
