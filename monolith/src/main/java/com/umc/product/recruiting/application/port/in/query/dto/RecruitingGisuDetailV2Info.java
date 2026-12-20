package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public record RecruitingGisuDetailV2Info(
    Long gisuId,
    Long generation,
    Instant startAt,
    Instant endAt,
    boolean active,
    Instant recruitingStartAt,
    Instant recruitingEndAt,
    boolean canEdit,
    boolean canEditRecruitingStart,
    boolean canEditParts,
    boolean canDeleteParts,
    boolean canDelete,
    List<RecruitingActivityPartInfo> parts
) {
    public static RecruitingGisuDetailV2Info of(GisuInfo gisu, boolean canManage, Instant now,
                                               List<RecruitingActivityPartInfo> parts) {
        boolean open = canManage && !gisu.settingsClosed(now);
        boolean editable = open && (gisu.recruitingStartAt() != null || !gisu.isActive());
        return new RecruitingGisuDetailV2Info(
            gisu.gisuId(),
            gisu.generation(),
            gisu.startAt(),
            gisu.endAt(),
            gisu.isActive(),
            gisu.recruitingStartAt(),
            gisu.recruitingEndAt(),
            editable,
            editable && (gisu.recruitingStartAt() == null || now.isBefore(gisu.recruitingStartAt())),
            open,
            open && gisu.recruitingStartAt() != null && now.isBefore(gisu.recruitingStartAt()),
            canManage && !gisu.deletionClosed(now),
            parts
        );
    }
}
