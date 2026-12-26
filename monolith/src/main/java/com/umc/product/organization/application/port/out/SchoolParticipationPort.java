package com.umc.product.organization.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo.SchoolLinkItem;

public interface SchoolParticipationPort {

    Set<Long> listSchoolIds(Long gisuId);

    Map<Long, SchoolSettings> listSettings(Long gisuId, Set<Long> schoolIds);

    boolean updateSettings(Long gisuId, Long schoolId, SchoolSettings settings);

    boolean register(Long gisuId, Long schoolId);

    boolean remove(Long gisuId, Long schoolId, UUID revision);

    record SchoolSettings(String schoolName, String shortName, String remark, String logoImageId,
                          boolean logoOverridden, List<SchoolLinkItem> links, Instant updatedAt, UUID revision) {
    }
}
