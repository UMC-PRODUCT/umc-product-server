package com.umc.product.organization.application.port.in.command;

import java.util.UUID;

import com.umc.product.organization.application.port.in.command.dto.CreateSchoolCommand;
import com.umc.product.organization.application.port.in.command.dto.UpdateSchoolCommand;

public interface ManageSchoolParticipationUseCase {

    Long register(Long gisuId, Long existingSchoolId, CreateSchoolCommand command);

    void lockForSettings(Long gisuId);

    void update(Long gisuId, Long schoolId, UpdateSchoolCommand command, boolean removeLogo, UUID revision);

    default void remove(Long gisuId, Long schoolId) {
        remove(gisuId, schoolId, null);
    }

    void remove(Long gisuId, Long schoolId, UUID revision);
}
