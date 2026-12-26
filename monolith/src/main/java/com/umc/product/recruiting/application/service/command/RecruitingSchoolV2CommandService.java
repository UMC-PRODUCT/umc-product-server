package com.umc.product.recruiting.application.service.command;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ManageSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolV2UseCase;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;
import com.umc.product.recruiting.application.service.RecruitingSettingsSchoolAccess;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
import com.umc.product.storage.domain.enums.FileCategory;
import com.umc.product.storage.domain.exception.StorageErrorCode;
import com.umc.product.storage.domain.exception.StorageException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingSchoolV2CommandService implements ManageRecruitingSchoolV2UseCase {

    private final RecruitingSettingsSchoolAccess schoolAccess;
    private final ManageSchoolParticipationUseCase schools;
    private final GetSchoolParticipationUseCase getSchool;
    private final GetFileUseCase files;
    private final LoadRecruitingSeasonPort seasons;

    @Override
    public SchoolDetailInfo register(Long memberId, Long gisuId,
                                     Long challengerRoleId, Long schoolId, CreateSchoolCommand command) {
        RecruitingSettingsRoleSelection.require(schoolAccess.inGisu(memberId, gisuId, challengerRoleId)
            .role().centralMember());
        validateLogo(memberId, command.logoImageId());
        return getSchool.getByGisuAndSchool(gisuId, schools.register(gisuId, schoolId, command));
    }

    @Override
    public SchoolDetailInfo update(Long memberId, Long gisuId,
                                   Long challengerRoleId, Long schoolId, UpdateSchoolCommand command,
                                   boolean removeLogo, UUID revision) {
        schoolAccess.requireEdit(memberId, gisuId, challengerRoleId, schoolId);
        validateLogo(memberId, command.logoImageId());
        schools.update(gisuId, schoolId, command, removeLogo, revision);
        return getSchool.getByGisuAndSchool(gisuId, schoolId);
    }

    @Override
    public void remove(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, UUID revision) {
        RecruitingSettingsRoleSelection.require(schoolAccess.inGisu(memberId, gisuId, challengerRoleId)
            .role().centralMember());
        if (seasons.existsByGisuIdAndSchoolId(gisuId, schoolId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_PARTICIPATION_CONFLICT,
                "연결된 모집 시즌이 있어 학교의 기수 참여를 해제할 수 없어요.");
        }
        schools.remove(gisuId, schoolId, revision);
    }

    private void validateLogo(Long memberId, String fileId) {
        if (fileId != null && files.batchGetUsableByIds(List.of(fileId), memberId).getFirst().category()
            != FileCategory.SCHOOL_LOGO) {
            throw new StorageException(StorageErrorCode.FILE_USE_FORBIDDEN);
        }
    }
}
