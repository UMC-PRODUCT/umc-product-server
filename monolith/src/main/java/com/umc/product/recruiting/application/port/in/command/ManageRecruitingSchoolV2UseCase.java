package com.umc.product.recruiting.application.port.in.command;

import java.util.UUID;

import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;

public interface ManageRecruitingSchoolV2UseCase {

    SchoolDetailInfo register(Long memberId, Long gisuId,
                              Long challengerRoleId, Long schoolId, CreateSchoolCommand command);

    SchoolDetailInfo update(Long memberId, Long gisuId,
                            Long challengerRoleId, Long schoolId, UpdateSchoolCommand command,
                            boolean removeLogo, UUID revision);

    void remove(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId, UUID revision);
}
