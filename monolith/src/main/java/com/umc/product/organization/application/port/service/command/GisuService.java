package com.umc.product.organization.application.port.service.command;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadChapterPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class GisuService implements ManageGisuUseCase {

    private final LoadGisuPort loadGisuPort;
    private final SaveGisuPort saveGisuPort;
    private final LoadChapterPort loadChapterPort;
    private final Clock clock;

    @Override
    public Long create(CreateGisuCommand command) {
        loadGisuPort.lockGenerationChanges();
        return saveNewGisu(command);
    }

    @Override
    public Long createForSettings(CreateGisuCommand command) {
        loadGisuPort.lockGenerationChanges();
        ZoneId korea = ZoneId.of("Asia/Seoul");
        LocalDate today = clock.instant().atZone(korea).toLocalDate();
        // 기수 번호 내림차순 첫 항목이 최근 기수다.
        loadGisuPort.findAll(PageRequest.ofSize(1)).stream().findFirst().ifPresent(latest -> {
            LocalDate opensAt = latest.getEndAt().atZone(korea).toLocalDate().minusDays(50);
            if (today.isBefore(opensAt)) {
                throw new OrganizationDomainException(OrganizationErrorCode.GISU_CREATION_TOO_EARLY);
            }
        });
        return saveNewGisu(command);
    }

    private Long saveNewGisu(CreateGisuCommand command) {
        validateGenerationNotDuplicated(command);

        Gisu gisu = Gisu.create(
            command.generation(), command.startAt(), command.endAt(), false
        );

        gisu.configureRecruiting(command.recruitingStartAt(), command.recruitingEndAt(), clock.instant());
        return saveGisuPort.save(gisu).getId();
    }


    @Override
    public void update(Long gisuId, ReviseGisuCommand command) {
        loadGisuPort.lockGenerationChanges();
        Gisu gisu = loadGisuPort.getByIdForUpdate(gisuId);
        if (gisu.getRecruitingEndAt() != null && !clock.instant().isBefore(gisu.getRecruitingEndAt())) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_SETTINGS_CLOSED);
        }
        if (gisu.isActive() && gisu.getRecruitingEndAt() == null) {
            throw new OrganizationDomainException(OrganizationErrorCode.ACTIVE_GISU_UPDATE_FORBIDDEN);
        }
        Long generation = Optional.ofNullable(command.generation()).orElse(gisu.getGeneration());
        if (!generation.equals(gisu.getGeneration()) && loadGisuPort.existsByGeneration(generation)) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_ALREADY_EXISTS);
        }
        gisu.revise(generation, Optional.ofNullable(command.startAt()).orElse(gisu.getStartAt()),
            Optional.ofNullable(command.endAt()).orElse(gisu.getEndAt()));
        gisu.configureRecruiting(command.recruitingStartAt(), command.recruitingEndAt(), clock.instant());
    }

    @Override
    public void lockForSettingsUpdate(Long gisuId, boolean revisingGisuInfo) {
        // 기수 정보 수정과 같은 순서로 잠근다.
        if (revisingGisuInfo) {
            loadGisuPort.lockGenerationChanges();
        }
        loadGisuPort.getByIdForUpdate(gisuId);
    }

    @Override
    public void deleteGisu(Long gisuId) {
        Gisu gisu = loadGisuPort.getById(gisuId);
        validateNoChapters(gisuId);
        saveGisuPort.delete(gisu);
    }

    @Override
    public void deleteGisuForSettings(Long gisuId) {
        Gisu gisu = loadGisuPort.getByIdForUpdate(gisuId);
        if (gisu.getRecruitingStartAt() != null && !clock.instant().isBefore(gisu.getRecruitingStartAt())) {
            throw new OrganizationDomainException(OrganizationErrorCode.RECRUITING_STARTED_DELETE_FORBIDDEN);
        }
        if (!clock.instant().isBefore(gisu.getEndAt())) {
            throw new OrganizationDomainException(OrganizationErrorCode.ENDED_GISU_DELETE_FORBIDDEN);
        }
        validateNoChapters(gisuId);
        saveGisuPort.deleteForSettings(gisu);
    }

    private void validateNoChapters(Long gisuId) {
        if (loadChapterPort.existsByGisuId(gisuId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_HAS_ASSOCIATED_CHAPTERS);
        }
    }

    @Override
    public void updateActiveGisu(Long gisuId) {

        Optional<Gisu> oldActiveGisuOptional = loadGisuPort.findActiveGisuWithLock();

        // 활성화하려는 기수가 이미 활성 상태인 경우, 추가 작업 없이 종료
        if (oldActiveGisuOptional.isPresent() && oldActiveGisuOptional.get().getId().equals(gisuId)) {
            return;
        }

        // 기존 활성 기수가 있다면 비활성화
        oldActiveGisuOptional.ifPresent(Gisu::inactive);

        // 새로운 기수를 활성화
        Gisu newGisu = loadGisuPort.getByIdForUpdate(gisuId);
        newGisu.active();
    }

    private void validateGenerationNotDuplicated(CreateGisuCommand command) {
        if (loadGisuPort.existsByGeneration(command.generation())) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_ALREADY_EXISTS);
        }
    }
}
