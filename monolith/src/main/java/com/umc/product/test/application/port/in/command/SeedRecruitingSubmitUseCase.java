package com.umc.product.test.application.port.in.command;

import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitCommand;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitResult;

public interface SeedRecruitingSubmitUseCase {

    SeedRecruitingSubmitResult seed(SeedRecruitingSubmitCommand command);
}
