package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolLogoV2UseCase;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;
import com.umc.product.recruiting.application.service.RecruitingSettingsSchoolAccess;
import com.umc.product.storage.application.port.in.command.ManageFileUseCase;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;
import com.umc.product.storage.application.port.in.command.dto.PrepareFileUploadCommand;
import com.umc.product.storage.domain.enums.FileCategory;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingSchoolLogoV2CommandService implements ManageRecruitingSchoolLogoV2UseCase {

    private final RecruitingSettingsSchoolAccess schoolAccess;
    private final GetSchoolParticipationUseCase schools;
    private final GetGisuUseCase gisus;
    private final ManageFileUseCase files;

    @Override
    public FileUploadInfo prepare(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, String fileName,
                                  String contentType, Long fileSize) {
        requireWrite(memberId, gisuId, challengerRoleId, schoolId);
        return files.getFileUploadUrl(PrepareFileUploadCommand.schoolLogo(fileName, contentType, fileSize, memberId));
    }

    @Override
    public void confirm(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, String fileId) {
        requireWrite(memberId, gisuId, challengerRoleId, schoolId);
        files.confirmUploadForOwner(fileId, memberId, FileCategory.SCHOOL_LOGO);
    }

    private void requireWrite(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId) {
        if (schoolId == null) {
            RecruitingSettingsRoleSelection.require(schoolAccess.inGisu(memberId, gisuId, challengerRoleId)
                .role().centralMember());
            gisus.getById(gisuId);
            return;
        }
        schoolAccess.requireEdit(memberId, gisuId, challengerRoleId, schoolId);
        schools.getByGisuAndSchool(gisuId, schoolId);
    }
}
