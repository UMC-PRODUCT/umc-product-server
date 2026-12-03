package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolLogoV2UseCase;
import com.umc.product.storage.application.port.in.command.ManageFileUseCase;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;
import com.umc.product.storage.application.port.in.command.dto.PrepareFileUploadCommand;
import com.umc.product.storage.domain.enums.FileCategory;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingSchoolLogoV2CommandService implements ManageRecruitingSchoolLogoV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetGisuUseCase gisus;
    private final ManageFileUseCase files;

    @Override
    public FileUploadInfo prepare(Long memberId, Long gisuId, String fileName, String contentType, Long fileSize) {
        requireWrite(memberId, gisuId);
        return files.getFileUploadUrl(PrepareFileUploadCommand.schoolLogo(fileName, contentType, fileSize, memberId));
    }

    @Override
    public void confirm(Long memberId, Long gisuId, String fileId) {
        requireWrite(memberId, gisuId);
        files.confirmUploadForOwner(fileId, memberId, FileCategory.SCHOOL_LOGO);
    }

    private void requireWrite(Long memberId, Long gisuId) {
        if (!authority.isCentralCoreInGisu(memberId, gisuId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        gisus.getById(gisuId);
    }
}
