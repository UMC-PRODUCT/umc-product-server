package com.umc.product.organization.application.port.in.query.dto.school;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.umc.product.organization.domain.enums.SchoolLinkType;


public record SchoolDetailInfo(
    Long chapterId,
    String chapterName,
    String schoolName,
    String shortName,
    Long schoolId,
    String remark,
    String logoImageUrl,
    List<SchoolLinkItem> links,
    boolean isActive,
    Instant createdAt,
    Instant updatedAt,
    @JsonInclude(JsonInclude.Include.NON_NULL) UUID revision
) {
    public SchoolDetailInfo(Long chapterId, String chapterName, String schoolName, String shortName, Long schoolId,
                            String remark, String logoImageUrl, List<SchoolLinkItem> links, boolean isActive,
                            Instant createdAt, Instant updatedAt) {
        this(chapterId, chapterName, schoolName, shortName, schoolId, remark, logoImageUrl, links, isActive,
            createdAt, updatedAt, null);
    }

    public record SchoolLinkItem(
        String title,
        SchoolLinkType type,
        String url
    ) {
    }

}
