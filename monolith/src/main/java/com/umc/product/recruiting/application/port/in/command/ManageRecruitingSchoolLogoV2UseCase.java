package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;

public interface ManageRecruitingSchoolLogoV2UseCase {

    FileUploadInfo prepare(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, String fileName,
                           String contentType, Long fileSize);

    void confirm(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, String fileId);
}
