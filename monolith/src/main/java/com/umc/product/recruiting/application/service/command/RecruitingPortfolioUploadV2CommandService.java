package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.recruiting.application.port.in.command.ManageRecruitingPortfolioUploadV2UseCase;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.storage.application.port.in.command.ManageFileUseCase;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;
import com.umc.product.storage.application.port.in.command.dto.PrepareFileUploadCommand;
import com.umc.product.storage.domain.enums.FileCategory;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class RecruitingPortfolioUploadV2CommandService implements ManageRecruitingPortfolioUploadV2UseCase {

    /**
     * 업로드는 화면에서 제출 버튼이 열려 있을 때만 시작한다. 제출 유예는 이미 누른 제출이 늦게 도착할 때만 쓴다.
     */
    private static final Duration NO_CLOSING_GRACE = Duration.ZERO;

    private final RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    private final ManageFileUseCase files;
    private final Clock clock;

    @Override
    public FileUploadInfo prepare(Long memberId, Long noticeId, String fileName, String contentType, Long fileSize) {
        Instant now = Instant.now(clock);
        RecruitingApplicant applicant = eligibilityEvaluator.getApplicant(memberId);
        RecruitingApplicationForm notice = eligibilityEvaluator.getTarget(noticeId, now);
        eligibilityEvaluator.evaluate(notice, applicant, now, NO_CLOSING_GRACE).requireApplicable();
        return files.getFileUploadUrl(
            PrepareFileUploadCommand.portfolio(fileName, contentType, fileSize, memberId)
        );
    }

    @Override
    public void confirm(Long memberId, String fileId) {
        files.confirmUploadForOwner(fileId, memberId, FileCategory.PORTFOLIO);
    }
}
