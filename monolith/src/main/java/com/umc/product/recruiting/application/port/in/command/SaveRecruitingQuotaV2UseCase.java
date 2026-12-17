package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.recruiting.application.port.in.command.dto.SaveRecruitingQuotaV2Command;

public interface SaveRecruitingQuotaV2UseCase {

    void save(SaveRecruitingQuotaV2Command command);
}
