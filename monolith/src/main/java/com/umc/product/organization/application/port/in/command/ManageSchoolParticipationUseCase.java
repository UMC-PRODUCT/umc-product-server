package com.umc.product.organization.application.port.in.command;

import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;

public interface ManageSchoolParticipationUseCase {

    Long register(Long gisuId, Long existingSchoolId, CreateSchoolCommand command);

    void lockForSettings(Long gisuId);

    void update(Long gisuId, Long schoolId, UpdateSchoolCommand command, boolean removeLogo);

    void remove(Long gisuId, Long schoolId);
}
