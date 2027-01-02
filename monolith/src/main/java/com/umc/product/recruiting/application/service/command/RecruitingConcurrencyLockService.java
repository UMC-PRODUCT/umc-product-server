package com.umc.product.recruiting.application.service.command;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.LockRecruitingApplicantPort;
import com.umc.product.recruiting.application.port.out.dto.RecruitingApplicantLockTarget;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingConcurrencyLockService {

    private final LoadRecruitingApplicationPort loadApplicationPort;
    private final LoadRecruitingRoundPort loadRoundPort;
    private final LockRecruitingApplicantPort lockApplicantPort;

    /**
     * 제출 락은 바로 포기해 연타 요청이 DB 연결을 오래 쥐지 않게 하고, 기수·회원 락은 운영진 작업과 겹쳐도 기다려서 잡는다.
     */
    public void lockNewApplicant(
        RecruitingRound round,
        Long applicantMemberId,
        String normalizedEmail,
        Duration applicantLockTimeout
    ) {
        if (!lockApplicantPort.tryLockSubmission(round.getId(), applicantMemberId)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_SUBMISSION_IN_PROGRESS);
        }
        lockApplicantPort.lockByGisuAndApplicant(
            round.getSeason().getGisuId(),
            applicantMemberId,
            List.of(normalizedEmail),
            applicantLockTimeout
        );
    }

    public RecruitingApplication lockApplicantThenApplication(
        Long applicationId,
        Collection<String> additionalNormalizedEmails
    ) {
        RecruitingApplicantLockTarget target = loadApplicationPort.getApplicantLockTarget(applicationId);
        Collection<String> emails = Stream.concat(
            Stream.of(target.applicantEmail()),
            additionalNormalizedEmails.stream()
        ).toList();
        lockApplicantPort.lockByGisuAndApplicant(
            target.gisuId(),
            target.applicantMemberId(),
            emails
        );
        return loadApplicationPort.getByIdWithDetailsForUpdate(applicationId);
    }

    public RecruitingApplication lockApplication(Long applicationId) {
        return loadApplicationPort.getByIdWithDetailsForUpdate(applicationId);
    }

    public List<RecruitingApplication> lockApplications(Collection<Long> applicationIds) {
        return applicationIds.stream()
            .distinct()
            .sorted()
            .map(loadApplicationPort::getByIdWithDetailsForUpdate)
            .toList();
    }

    public RecruitingApplication lockRoundThenApplication(Long applicationId) {
        Long roundId = loadApplicationPort.getRoundIdByApplicationId(applicationId);
        loadRoundPort.getByIdForUpdate(roundId);
        return loadApplicationPort.getByIdWithDetailsForUpdate(applicationId);
    }

    public RecruitingRound lockRound(Long roundId) {
        return loadRoundPort.getByIdForUpdate(roundId);
    }
}
