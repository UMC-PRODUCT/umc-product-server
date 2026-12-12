package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationSubmittedV2Info;

public interface SubmitRecruitingApplicationV2UseCase {

    /**
     * 로그인한 회원이 내 학교 공고에 지원서를 한 번에 제출합니다. 지원할 수 없으면 첫 사유의 409로 거절하고 아무것도 남기지 않습니다.
     * 같은 공고에 v1로 만든 본인 작성 중 지원서가 있으면 그 지원서를 이어서 제출합니다.
     */
    RecruitingApplicationSubmittedV2Info submit(SubmitRecruitingApplicationV2Command command);
}
