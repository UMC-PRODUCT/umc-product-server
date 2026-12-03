package com.umc.product.organization.application.port.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ManageSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.command.ManageSchoolUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.application.port.out.query.LoadSchoolPort;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class SchoolParticipationCommandService implements ManageSchoolParticipationUseCase {

    private final LoadGisuPort gisus;
    private final LoadSchoolPort schools;
    private final ManageSchoolUseCase manageSchool;
    private final SchoolParticipationPort participants;
    private final GetChapterUseCase chapters;

    @Override
    public Long register(Long gisuId, Long existingSchoolId, CreateSchoolCommand command) {
        gisus.getByIdForUpdate(gisuId);
        Long schoolId;
        if (existingSchoolId != null) {
            schoolId = schools.findById(existingSchoolId).getId();
        } else {
            boolean nameExists = schools.findAllNames().stream()
                .anyMatch(school -> school.schoolName().equalsIgnoreCase(command.schoolName()));
            if (nameExists) {
                throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_PARTICIPATION_CONFLICT,
                    "같은 이름의 학교가 있어요. 기존 학교를 선택해주세요.");
            }
            schoolId = manageSchool.create(command);
        }
        if (!participants.register(gisuId, schoolId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_PARTICIPATION_CONFLICT);
        }
        return schoolId;
    }

    @Override
    public void update(Long gisuId, Long schoolId, UpdateSchoolCommand command, boolean removeLogo) {
        gisus.getByIdForUpdate(gisuId);
        requireParticipation(gisuId, schoolId);
        if (participants.participatesInAnotherGisu(gisuId, schoolId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_SHARED_SETTINGS_CONFLICT);
        }
        manageSchool.updateSchool(schoolId, command);
        if (removeLogo) {
            schools.findById(schoolId).removeLogo();
        }
    }

    @Override
    public void remove(Long gisuId, Long schoolId) {
        gisus.getByIdForUpdate(gisuId);
        requireParticipation(gisuId, schoolId);
        if (chapters.findByGisuAndSchool(gisuId, schoolId).isPresent()) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_PARTICIPATION_CONFLICT);
        }
        participants.remove(gisuId, schoolId);
    }

    private void requireParticipation(Long gisuId, Long schoolId) {
        if (!participants.listSchoolIds(gisuId).contains(schoolId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_NOT_FOUND);
        }
    }
}
