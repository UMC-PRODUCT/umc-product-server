package com.umc.product.recruiting.application.port.out;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;

public interface RecruitingActivityPartPort {
    void saveAll(Long gisuId, List<String> names);

    List<RecruitingActivityPartInfo> listByGisuId(Long gisuId);

    List<RecruitingActivityPartInfo> listByGisuIdForUpdate(Long gisuId);

    void deleteByGisuIdAndIds(Long gisuId, List<Long> partIds);

    void renameAll(Long gisuId, Map<Long, String> names);

    Optional<RecruitingActivityPartInfo> findByGisuIdAndPartId(Long gisuId, Long partId);
}
