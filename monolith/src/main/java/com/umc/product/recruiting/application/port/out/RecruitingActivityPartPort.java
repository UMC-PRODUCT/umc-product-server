package com.umc.product.recruiting.application.port.out;

import java.util.List;
import java.util.Optional;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;

public interface RecruitingActivityPartPort {
    void saveAll(Long gisuId, List<String> names);

    List<RecruitingActivityPartInfo> listByGisuId(Long gisuId);

    Optional<RecruitingActivityPartInfo> findByGisuIdAndPartId(Long gisuId, Long partId);
}
