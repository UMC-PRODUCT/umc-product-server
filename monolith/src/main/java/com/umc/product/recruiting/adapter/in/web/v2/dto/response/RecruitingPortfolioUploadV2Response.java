package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "포트폴리오 업로드 준비 결과")
public record RecruitingPortfolioUploadV2Response(
    @Schema(description = "올릴 파일 ID. 업로드 완료 API와 지원서 제출의 `fileIds`에 씁니다")
    String fileId,
    @Schema(description = "파일을 올릴 주소(서명된 URL). 서버를 거치지 않고 이 주소로 바로 올립니다")
    String uploadUrl,
    @Schema(description = "업로드 요청 메서드", example = "PUT")
    String uploadMethod,
    @Schema(description = "업로드 요청에 그대로 붙일 헤더. 빠지면 서명이 맞지 않아 업로드가 거절됩니다")
    Map<String, String> headers,
    @Schema(description = "업로드 주소 만료 시각. 지나면 업로드 준비를 다시 합니다")
    Instant expiresAt
) {

    public static RecruitingPortfolioUploadV2Response from(FileUploadInfo info) {
        return new RecruitingPortfolioUploadV2Response(
            info.fileId(),
            info.uploadUrl(),
            info.uploadMethod(),
            info.headers(),
            info.expiresAt().atZone(ZoneId.systemDefault()).toInstant()
        );
    }
}
