package com.umc.product.recruiting.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Pattern;

import com.umc.product.common.BaseEntity;
import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationRegistrationStatus;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
    name = "recruiting_application",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_recruiting_application_round_email",
            columnNames = {"recruiting_round_id", "applicant_email"}
        ),
        @UniqueConstraint(
            name = "uk_recruiting_application_round_member",
            columnNames = {"recruiting_round_id", "applicant_member_id"}
        ),
        @UniqueConstraint(
            name = "uk_recruiting_application_email_key",
            columnNames = {"applicant_email", "application_key"}
        )
    }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitingApplication extends BaseEntity {

    private static final Pattern APPLICATION_KEY_PATTERN = Pattern.compile("[A-Z0-9]{6}");

    /**
     * 내 지원서 목록 순서. 제출 시각이 늦은 것 먼저, 같으면 ID가 큰 것 먼저, 제출 시각이 없으면 맨 뒤다.
     */
    public static final Comparator<RecruitingApplication> NEWEST_SUBMITTED_FIRST = Comparator
        .comparing(RecruitingApplication::getSubmittedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(RecruitingApplication::getId, Comparator.reverseOrder());

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recruiting_round_id", nullable = false)
    private RecruitingRound round;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recruiting_application_form_id", nullable = false)
    private RecruitingApplicationForm applicationForm;

    @Column(nullable = false, name = "form_response_id")
    private Long formResponseId;

    @Column(name = "form_response_access_key", length = 128)
    private String formResponseAccessKey;

    @Column(name = "applicant_member_id")
    private Long applicantMemberId;

    @Embedded
    private RecruitingApplicantProfile applicantProfile;

    @Column(name = "privacy_term_id")
    private Long privacyTermId;

    @Column(name = "privacy_agreed_at")
    private Instant privacyAgreedAt;

    @Column(name = "application_key", nullable = false, length = 6)
    private String applicationKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "accepted_track")
    private ChallengerTrack acceptedTrack;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecruitingApplicationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, name = "registration_status")
    private RecruitingApplicationRegistrationStatus registrationStatus;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "status_changed_member_id")
    private Long statusChangedMemberId;

    @Column(name = "status_change_reason")
    private String statusChangeReason;

    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    @Builder(access = AccessLevel.PRIVATE)
    private RecruitingApplication(
        RecruitingApplicationForm applicationForm,
        Long formResponseId,
        String formResponseAccessKey,
        Long applicantMemberId,
        RecruitingApplicantProfile applicantProfile,
        String applicationKey,
        Long privacyTermId,
        Instant privacyAgreedAt
    ) {
        validateRequired(
            applicationForm,
            formResponseId,
            formResponseAccessKey,
            applicantMemberId,
            applicantProfile,
            applicationKey,
            privacyTermId,
            privacyAgreedAt
        );
        this.round = applicationForm.getRound();
        this.applicationForm = applicationForm;
        this.formResponseId = formResponseId;
        this.formResponseAccessKey = formResponseAccessKey;
        this.applicantMemberId = applicantMemberId;
        this.applicantProfile = applicantProfile;
        this.applicationKey = applicationKey;
        this.privacyTermId = privacyTermId;
        this.privacyAgreedAt = privacyAgreedAt;
        this.status = RecruitingApplicationStatus.DRAFT;
        this.registrationStatus = RecruitingApplicationRegistrationStatus.NOT_READY;
    }

    public static RecruitingApplication createMemberDraft(
        RecruitingApplicationForm applicationForm,
        Long formResponseId,
        Long applicantMemberId,
        RecruitingApplicantProfile applicantProfile,
        String applicationKey
    ) {
        return RecruitingApplication.builder()
            .applicationForm(applicationForm)
            .formResponseId(formResponseId)
            .applicantMemberId(applicantMemberId)
            .applicantProfile(applicantProfile)
            .applicationKey(applicationKey)
            .build();
    }

    public static RecruitingApplication createAnonymousDraft(
        RecruitingApplicationForm applicationForm,
        Long formResponseId,
        String formResponseAccessKey,
        RecruitingApplicantProfile applicantProfile,
        String applicationKey,
        Long privacyTermId,
        Instant privacyAgreedAt
    ) {
        return RecruitingApplication.builder()
            .applicationForm(applicationForm)
            .formResponseId(formResponseId)
            .formResponseAccessKey(formResponseAccessKey)
            .applicantProfile(applicantProfile)
            .applicationKey(applicationKey)
            .privacyTermId(privacyTermId)
            .privacyAgreedAt(privacyAgreedAt)
            .build();
    }

    public void updateDraft(Long requesterMemberId, RecruitingApplicantProfile applicantProfile) {
        validateEditable();
        validateApplicant(requesterMemberId);
        updateApplicantProfile(applicantProfile);
    }

    public void updateAnonymous(String credentialEmail, RecruitingApplicantProfile applicantProfile) {
        validateEditable();
        validateAnonymousApplicant(credentialEmail);
        updateApplicantProfile(applicantProfile);
    }

    public void recordPrivacyConsent(Long termId, Instant agreedAt) {
        if (termId == null || termId <= 0 || agreedAt == null) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_PRIVACY_CONSENT);
        }
        this.privacyTermId = termId;
        this.privacyAgreedAt = agreedAt;
    }

    public void acceptTrack(ChallengerTrack track) {
        if (!applicantProfile.includesTrack(track)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_ACCEPTED_TRACK);
        }
        this.acceptedTrack = track;
    }

    public void validateApplicant(Long memberId) {
        if (memberId == null || !memberId.equals(applicantMemberId)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_APPLICANT_MISMATCH);
        }
    }

    public void submit(Long memberId) {
        submit(memberId, Instant.now());
    }

    /**
     * 요청에서 한 번 잡은 시각을 제출 시각으로 남긴다.
     */
    public void submit(Long memberId, Instant submittedAt) {
        validateApplicant(memberId);
        transitionTo(RecruitingApplicationStatus.SUBMITTED, memberId, null);
        this.submittedAt = submittedAt;
    }

    public void submitAnonymous(String credentialEmail) {
        validateAnonymousApplicant(credentialEmail);
        transitionTo(RecruitingApplicationStatus.SUBMITTED, null, null);
        this.submittedAt = Instant.now();
    }

    public void cancel(Long memberId, String reason) {
        validateApplicant(memberId);
        transitionTo(RecruitingApplicationStatus.CANCELLED, memberId, reason);
    }

    public void cancelAnonymous(String credentialEmail) {
        validateAnonymousApplicant(credentialEmail);
        transitionTo(RecruitingApplicationStatus.CANCELLED, null, null);
    }

    public void failDocument(Long memberId, String reason) {
        transitionTo(RecruitingApplicationStatus.DOCUMENT_FAILED, memberId, reason);
    }

    public void skipInterview(Long memberId, String reason) {
        transitionTo(RecruitingApplicationStatus.INTERVIEW_SKIPPED, memberId, reason);
    }

    public void assignInterview(Long memberId, String reason) {
        transitionTo(RecruitingApplicationStatus.INTERVIEW_ASSIGNED, memberId, reason);
    }

    public void passFinal(Long memberId, String reason, ChallengerTrack acceptedTrack) {
        acceptTrack(acceptedTrack);
        transitionTo(RecruitingApplicationStatus.FINAL_PASSED, memberId, reason);
    }

    public void failFinal(Long memberId, String reason) {
        transitionTo(RecruitingApplicationStatus.FINAL_FAILED, memberId, reason);
    }

    public void markRegistrationReady(Long memberId) {
        RecruitingApplicationLifecyclePolicy.requireFinalPassed(status);
        requireRegistrationStatus(RecruitingApplicationRegistrationStatus.NOT_READY);
        if (acceptedTrack == null) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_ACCEPTED_TRACK);
        }
        this.registrationStatus = RecruitingApplicationRegistrationStatus.READY;
        recordStatusChange(memberId, null);
    }

    public void cancelRegistrationReady(Long memberId) {
        RecruitingApplicationLifecyclePolicy.requireFinalPassed(status);
        requireRegistrationStatus(RecruitingApplicationRegistrationStatus.READY);
        this.registrationStatus = RecruitingApplicationRegistrationStatus.NOT_READY;
        recordStatusChange(memberId, null);
    }

    public void register(Long memberId) {
        RecruitingApplicationLifecyclePolicy.requireFinalPassed(status);
        requireRegistrationStatus(RecruitingApplicationRegistrationStatus.READY);
        this.registrationStatus = RecruitingApplicationRegistrationStatus.REGISTERED;
        recordStatusChange(memberId, null);
    }

    public boolean allowsReapplication() {
        return !blocksReapplication();
    }

    public boolean blocksReapplication() {
        return status.blocksReapplication();
    }

    /**
     * 지금 이 지원서가 같은 기수의 다른 지원을 막는지 본다.
     * 서류·최종 불합격은 그 결과의 발표 전까지 막고(결과를 짐작하지 못하게),
     * 접수가 끝난 회차에 남은 작성 중 지원서는 막지 않는다(v2에는 철회가 없어 풀 방법이 없으므로).
     */
    public boolean blocksReapplicationAt(Instant currentTime) {
        return switch (status) {
            case DRAFT -> !round.isClosedAt(currentTime);
            case DOCUMENT_FAILED -> !round.isDocumentResultPublishedAt(currentTime);
            case FINAL_FAILED -> !round.isFinalResultPublishedAt(currentTime);
            default -> status.blocksReapplication();
        };
    }

    public boolean isMemberDraftOf(Long memberId) {
        return status == RecruitingApplicationStatus.DRAFT
            && memberId != null
            && memberId.equals(applicantMemberId);
    }

    /**
     * 내 지원서 화면에 보이는지 본다. 본인이 제출한 지원서이고 회차가 지워지지 않았을 때만 보인다.
     * 작성 중·철회 지원서는 지원자에게 없는 것으로 본다({@link RecruitingApplicationState#from}).
     */
    public boolean isShownToApplicant(Long memberId) {
        return memberId != null
            && memberId.equals(applicantMemberId)
            && RecruitingApplicationState.from(status) == RecruitingApplicationState.SUBMITTED
            && !round.isDeleted();
    }

    /**
     * 이 지원서에 연결된 form 응답인지 본다. 응답 ID·폼 ID·응답자가 모두 같아야 한다.
     */
    public boolean isAnsweredBy(Long answeredFormResponseId, Long answeredFormId, Long respondentMemberId) {
        return Objects.equals(formResponseId, answeredFormResponseId)
            && Objects.equals(applicationForm.getFormId(), answeredFormId)
            && Objects.equals(applicantMemberId, respondentMemberId);
    }

    private static void validateRequired(
        RecruitingApplicationForm applicationForm,
        Long formResponseId,
        String formResponseAccessKey,
        Long applicantMemberId,
        RecruitingApplicantProfile applicantProfile,
        String applicationKey,
        Long privacyTermId,
        Instant privacyAgreedAt
    ) {
        if (applicationForm == null
            || formResponseId == null
            || applicantProfile == null) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_REQUIRED_FIELD);
        }
        if (applicationKey == null || !APPLICATION_KEY_PATTERN.matcher(applicationKey).matches()) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_KEY);
        }
        if (applicantMemberId == null) {
            if (formResponseAccessKey == null || formResponseAccessKey.isBlank()
                || privacyTermId == null || privacyTermId <= 0 || privacyAgreedAt == null) {
                throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_PRIVACY_CONSENT);
            }
            return;
        }
        if (formResponseAccessKey != null) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_REQUIRED_FIELD);
        }
    }

    public boolean isAnonymous() {
        return applicantMemberId == null;
    }

    public boolean isEditable() {
        return status == RecruitingApplicationStatus.DRAFT || status == RecruitingApplicationStatus.SUBMITTED;
    }

    public String getApplicantName() {
        return applicantProfile.getApplicantName();
    }

    public String getApplicantEmail() {
        return applicantProfile.getApplicantEmail();
    }

    public ChallengerTrack getFirstChoice() {
        return applicantProfile.getFirstChoice();
    }

    public ChallengerTrack getSecondChoice() {
        return applicantProfile.getSecondChoice();
    }

    private void transitionTo(RecruitingApplicationStatus targetStatus, Long memberId, String reason) {
        RecruitingApplicationLifecyclePolicy.requireTransition(status, targetStatus);
        this.status = targetStatus;
        recordStatusChange(memberId, reason);
    }

    private void validateEditable() {
        if (!isEditable()) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_TRANSITION);
        }
    }

    public void validateAnonymousApplicant(String credentialEmail) {
        if (!isAnonymous()
            || formResponseAccessKey == null
            || credentialEmail == null
            || !credentialEmail.equals(getApplicantEmail())) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND);
        }
    }

    private void updateApplicantProfile(RecruitingApplicantProfile applicantProfile) {
        if (applicantProfile == null) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_REQUIRED_FIELD);
        }
        this.applicantProfile = applicantProfile;
    }

    private void requireRegistrationStatus(RecruitingApplicationRegistrationStatus expectedStatus) {
        if (registrationStatus != expectedStatus) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_TRANSITION);
        }
    }

    private void recordStatusChange(Long memberId, String reason) {
        this.statusChangedMemberId = memberId;
        this.statusChangeReason = reason;
        this.statusChangedAt = Instant.now();
    }
}
