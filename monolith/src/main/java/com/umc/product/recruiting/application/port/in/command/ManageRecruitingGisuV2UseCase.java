package com.umc.product.recruiting.application.port.in.command;

import java.util.List;

import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public interface ManageRecruitingGisuV2UseCase {

    GisuInfo create(Long memberId, Long challengerRoleId, CreateGisuCommand command, List<String> partNames);

    GisuInfo update(Long memberId, Long gisuId, Long challengerRoleId, ReviseGisuCommand command);

    void delete(Long memberId, Long gisuId, Long challengerRoleId);
}
