package com.umc.product.curriculum.application.service.query;

import java.nio.charset.StandardCharsets;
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
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WeekInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.WorkbookInfo;
import com.umc.product.curriculum.application.port.out.LoadCurriculumPort;
import com.umc.product.curriculum.application.port.out.LoadOriginalWorkbookPort;
import com.umc.product.curriculum.application.port.out.LoadWeeklyCurriculumPort;
import com.umc.product.curriculum.domain.OriginalWorkbook;
import com.umc.product.curriculum.domain.WeeklyCurriculum;
import com.umc.product.curriculum.domain.exception.CurriculumDomainException;
import com.umc.product.curriculum.domain.exception.CurriculumErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurriculumSettingsQueryService implements GetCurriculumSettingsUseCase {

    private final LoadCurriculumPort curriculums;
    private final LoadWeeklyCurriculumPort weeks;
    private final LoadOriginalWorkbookPort workbooks;

    @Override
    public List<SummaryInfo> list(Long gisuId) {
        return curriculums.listByGisuId(gisuId).stream()
            .map(curriculum -> new SummaryInfo(curriculum.getId(), curriculum.getPart(), curriculum.getTitle()))
            .toList();
    }

    @Override
    public DetailInfo getById(Long gisuId, Long curriculumId) {
        return curriculums.findById(curriculumId)
            .filter(curriculum -> Objects.equals(curriculum.getGisuId(), gisuId))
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

    private DetailInfo detail(Long id, ChallengerPart part, String title) {
        List<WeeklyCurriculum> weekList = weeks.findByCurriculumId(id, null);
        Map<Long, List<WorkbookInfo>> workbookMap =
            workbooks.listByWeeklyCurriculumIds(weekList.stream().map(WeeklyCurriculum::getId).toList()).stream()
                .collect(Collectors.groupingBy(workbook -> workbook.getWeeklyCurriculum().getId(),
                    Collectors.mapping(this::toInfo, Collectors.toList())));
        return new DetailInfo(id, part, title, weekList.stream()
            .map(week -> new WeekInfo(week.getId(), week.getWeekNo(), week.isExtra(), week.getTitle(),
                week.getStartsAt(), week.getEndsAt(), workbookMap.getOrDefault(week.getId(), List.of())))
            .toList());
    }

    private WorkbookInfo toInfo(OriginalWorkbook workbook) {
        return new WorkbookInfo(workbook.getId(), workbook.getTitle(), workbook.getDescription(), workbook.getUrl(),
            workbook.getContent(), workbook.getType(), workbook.getOriginalWorkbookStatus());
    }
}
