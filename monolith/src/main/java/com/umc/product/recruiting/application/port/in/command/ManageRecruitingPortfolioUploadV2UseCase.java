package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;

public interface ManageRecruitingPortfolioUploadV2UseCase {

    /**
     * 지금 이 공고에 지원할 수 있는 회원에게만 포트폴리오 PDF 업로드 URL을 준다.
     * 지원할 수 없으면 지원 가능 여부의 첫 사유 오류로 거절한다.
     */
    FileUploadInfo prepare(Long memberId, Long noticeId, String fileName, String contentType, Long fileSize);

    /**
     * 본인이 올린 포트폴리오 파일만 업로드 완료로 등록한다.
     */
    void confirm(Long memberId, String fileId);
}
