package com.umc.product.recruiting.application.port.in.command;

import java.util.List;

import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.command.dto.EditRecruitingActivityPartCommand;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuWithPartsInfo;

public interface ManageRecruitingGisuV2UseCase {

    RecruitingGisuWithPartsInfo create(Long memberId, Long challengerRoleId, CreateGisuCommand command, List<String> partNames);

    GisuInfo update(Long memberId, Long gisuId, Long challengerRoleId, ReviseGisuCommand command,
                    List<EditRecruitingActivityPartCommand> partChanges, List<Long> deletePartIds);

    void delete(Long memberId, Long gisuId, Long challengerRoleId);
}
