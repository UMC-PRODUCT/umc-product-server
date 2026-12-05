package com.umc.product.curriculum.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.domain.enums.MissionType;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookStatus;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookType;

public final class CurriculumSettingsInfo {

    private CurriculumSettingsInfo() {
    }

    public record SummaryInfo(Long curriculumId, ChallengerPart part, String title, long workbookCount,
                              long missionCount, List<WeekSummaryInfo> weeks) {
    }

    public record WeekSummaryInfo(Long weekId, Long weekNo, boolean extra, String title, long workbookCount,
                                  long missionCount) {
    }

    public record DetailInfo(Long curriculumId, ChallengerPart part, String title, List<WeekInfo> weeks) {
    }

    public record WeekInfo(Long weekId, Long weekNo, boolean extra, String title, Instant startAt, Instant endAt,
                           List<WorkbookInfo> workbooks) {
    }

    public record WorkbookInfo(Long workbookId, String title, String description, String url, String content,
                               OriginalWorkbookType type, OriginalWorkbookStatus status, List<MissionInfo> missions) {
    }

    public record MissionInfo(Long missionId, String title, String description, MissionType missionType,
                              boolean necessary) {
    }

    public record PartInfo(String revision, List<DetailInfo> curriculums) {
    }
}
