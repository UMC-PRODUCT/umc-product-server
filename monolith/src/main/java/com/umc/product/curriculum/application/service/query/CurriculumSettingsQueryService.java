package com.umc.product.curriculum.application.service.query;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.query.GetCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.MissionInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekSummaryInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WorkbookInfo;
import com.umc.product.curriculum.application.port.out.LoadCurriculumPort;
import com.umc.product.curriculum.application.port.out.LoadOriginalWorkbookMissionPort;
import com.umc.product.curriculum.application.port.out.LoadOriginalWorkbookPort;
import com.umc.product.curriculum.application.port.out.LoadWeeklyCurriculumPort;
import com.umc.product.curriculum.domain.Curriculum;
import com.umc.product.curriculum.domain.OriginalWorkbook;
import com.umc.product.curriculum.domain.OriginalWorkbookMission;
import com.umc.product.curriculum.domain.WeeklyCurriculum;
import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurriculumSettingsQueryService implements GetCurriculumSettingsUseCase {

    private static final Comparator<WeeklyCurriculum> WEEK_ORDER = Comparator.comparing(
        WeeklyCurriculum::getSettingsOrder, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(WeeklyCurriculum::getWeekNo).thenComparing(WeeklyCurriculum::isExtra);

    private final LoadCurriculumPort curriculums;
    private final LoadWeeklyCurriculumPort weeks;
    private final LoadOriginalWorkbookPort workbooks;
    private final LoadOriginalWorkbookMissionPort missions;

    @Override
    public List<SummaryInfo> list(Long gisuId) {
        var list = curriculums.listByGisuId(gisuId);
        if (list.isEmpty()) {
            return List.of();
        }
        var weekList = weeks.listByCurriculumIds(list.stream().map(Curriculum::getId).toList());
        var workbookList = listWorkbooks(weekList);
        Map<Long, List<OriginalWorkbook>> workbooksByWeek = workbookList.stream()
            .collect(Collectors.groupingBy(workbook -> workbook.getWeeklyCurriculum().getId()));
        Map<Long, Long> missionCounts = listMissions(workbookList).stream()
            .collect(Collectors.groupingBy(mission -> mission.getOriginalWorkbook().getId(), Collectors.counting()));
        var summariesByCurriculum = weekList.stream().sorted(WEEK_ORDER)
            .collect(Collectors.groupingBy(week -> week.getCurriculum().getId(),
                Collectors.mapping(week -> toWeekSummary(week, workbooksByWeek, missionCounts), Collectors.toList())));
        return list.stream().map(curriculum ->
            toSummary(curriculum, summariesByCurriculum.getOrDefault(curriculum.getId(), List.of()))).toList();
    }

    private WeekSummaryInfo toWeekSummary(WeeklyCurriculum week, Map<Long, List<OriginalWorkbook>> workbooksByWeek,
                                          Map<Long, Long> missionCounts) {
        var workbookList = workbooksByWeek.getOrDefault(week.getId(), List.of());
        long missionCount = workbookList.stream()
            .mapToLong(workbook -> missionCounts.getOrDefault(workbook.getId(), 0L))
            .sum();
        return new WeekSummaryInfo(week.getId(), week.getWeekNo(), week.isExtra(), week.getTitle(),
            workbookList.size(), missionCount);
    }

    private SummaryInfo toSummary(Curriculum curriculum, List<WeekSummaryInfo> weekSummaries) {
        return new SummaryInfo(curriculum.getId(), curriculum.getPart(), curriculum.getTitle(),
            weekSummaries.stream().mapToLong(WeekSummaryInfo::workbookCount).sum(),
            weekSummaries.stream().mapToLong(WeekSummaryInfo::missionCount).sum(), weekSummaries);
    }

    @Override
    public DetailInfo getById(Long gisuId, Long curriculumId) {
        return curriculums.findById(curriculumId)
            .filter(curriculum -> Objects.equals(curriculum.getGisuId(), gisuId) && curriculum.getActivityPartId() == null)
            .map(curriculum -> detail(curriculum.getId(), curriculum.getPart(), curriculum.getTitle()))
            .orElseThrow(() -> new CurriculumDomainException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
    }

    @Override
    public PartInfo getPart(Long gisuId, ChallengerPart part) {
        List<DetailInfo> details = curriculums.findByGisuIdAndPart(gisuId, part)
            .map(curriculum -> List.of(detail(curriculum.id(), curriculum.part(), curriculum.title())))
            .orElseGet(List::of);
        String revision = DigestUtils.md5DigestAsHex((gisuId + ":" + part + ":" + details)
            .getBytes(StandardCharsets.UTF_8));
        return new PartInfo(revision, details);
    }

    @Override
    public PartInfo getActivityPart(Long gisuId, Long partId) {
        List<Curriculum> records = curriculums.listByActivityPart(gisuId, partId);
        List<WeeklyCurriculum> weekList = records.isEmpty() ? List.of()
            : weeks.listByCurriculumIds(records.stream().map(Curriculum::getId).toList());
        var weeksByCurriculum = weekList.stream().collect(Collectors.groupingBy(week -> week.getCurriculum().getId()));
        var allWorkbooks = listWorkbooks(weekList);
        var workbooksByWeek = allWorkbooks.stream().collect(Collectors.groupingBy(w -> w.getWeeklyCurriculum().getId()));
        var missionsByWorkbook = listMissions(allWorkbooks).stream()
            .collect(Collectors.groupingBy(mission -> mission.getOriginalWorkbook().getId()));
        List<DetailInfo> details = records.stream().map(curriculum -> {
            var ownWeeks = weeksByCurriculum.getOrDefault(curriculum.getId(), List.of());
            var ownWorkbooks = ownWeeks.stream()
                .flatMap(week -> workbooksByWeek.getOrDefault(week.getId(), List.of()).stream()).toList();
            var ownMissions = ownWorkbooks.stream()
                .flatMap(workbook -> missionsByWorkbook.getOrDefault(workbook.getId(), List.of()).stream()).toList();
            return detail(curriculum.getId(), null, curriculum.getTitle(), ownWeeks, ownWorkbooks, ownMissions);
        }).toList();
        String revision = DigestUtils.md5DigestAsHex((gisuId + ":activity:" + partId + ":" + details)
            .getBytes(StandardCharsets.UTF_8));
        return new PartInfo(revision, details);
    }

    private DetailInfo detail(Long id, ChallengerPart part, String title) {
        List<WeeklyCurriculum> weekList = weeks.findByCurriculumId(id, null);
        var workbookList = listWorkbooks(weekList);
        return detail(id, part, title, weekList, workbookList, listMissions(workbookList));
    }

    private DetailInfo detail(Long id, ChallengerPart part, String title, List<WeeklyCurriculum> weekList,
                              List<OriginalWorkbook> workbookList, List<OriginalWorkbookMission> missionList) {
        Map<Long, List<MissionInfo>> missionMap = missionList.stream()
            .sorted(Comparator.comparing(OriginalWorkbookMission::getId))
            .collect(Collectors.groupingBy(mission -> mission.getOriginalWorkbook().getId(),
                Collectors.mapping(mission -> new MissionInfo(mission.getId(), mission.getTitle(),
                    mission.getDescription(), mission.getMissionType(), mission.isNecessary()), Collectors.toList())));
        Map<Long, List<WorkbookInfo>> workbookMap = workbookList.stream()
            .sorted(Comparator.comparing(OriginalWorkbook::getSettingsOrder,
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(OriginalWorkbook::getId))
            .collect(Collectors.groupingBy(workbook -> workbook.getWeeklyCurriculum().getId(),
                Collectors.mapping(workbook -> toInfo(workbook, missionMap.getOrDefault(workbook.getId(), List.of())),
                    Collectors.toList())));
        return new DetailInfo(id, part, title, weekList.stream().sorted(WEEK_ORDER)
            .map(week -> new WeekInfo(week.getId(), week.getWeekNo(), week.isExtra(), week.getTitle(),
                week.getStartsAt(), week.getEndsAt(), workbookMap.getOrDefault(week.getId(), List.of())))
            .toList());
    }

    private List<OriginalWorkbook> listWorkbooks(List<WeeklyCurriculum> weekList) {
        return weekList.isEmpty() ? List.of()
            : workbooks.listByWeeklyCurriculumIds(weekList.stream().map(WeeklyCurriculum::getId).toList());
    }

    private List<OriginalWorkbookMission> listMissions(List<OriginalWorkbook> workbookList) {
        return workbookList.isEmpty() ? List.of()
            : missions.findByOriginalWorkbookIdIn(workbookList.stream().map(OriginalWorkbook::getId).toList());
    }

    private WorkbookInfo toInfo(OriginalWorkbook workbook, List<MissionInfo> missions) {
        return new WorkbookInfo(workbook.getId(), workbook.getTitle(), workbook.getDescription(), workbook.getUrl(),
            workbook.getContent(), workbook.getType(), workbook.getOriginalWorkbookStatus(), missions);
    }
}
