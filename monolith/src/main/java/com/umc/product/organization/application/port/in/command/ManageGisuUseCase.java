package com.umc.product.organization.application.port.in.command;

import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;

public interface ManageGisuUseCase {

    Long create(CreateGisuCommand command);

    Long createForSettings(CreateGisuCommand command);

    void update(Long gisuId, ReviseGisuCommand command);

    void lockForSettingsUpdate(Long gisuId, boolean revisingGisuInfo);

    void deleteGisu(Long gisuId);

    void deleteGisuForSettings(Long gisuId);

    void updateActiveGisu(Long gisuId);
}
