package com.umc.product.recruiting.application.port.out;

import java.util.Collection;
import java.util.List;

import com.umc.product.recruiting.domain.RecruitingApplication;

public interface SaveRecruitingApplicationPort {

    RecruitingApplication save(RecruitingApplication application);

    /**
     * 새 지원서를 바로 저장한다. 같은 회차에 같은 회원·이메일의 지원서가 이미 있으면 409 RECRUITING-0301이다.
     */
    RecruitingApplication saveNew(RecruitingApplication application);

    List<RecruitingApplication> saveAll(Collection<RecruitingApplication> applications);
}
