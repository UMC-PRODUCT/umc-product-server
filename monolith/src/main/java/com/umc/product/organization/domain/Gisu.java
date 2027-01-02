package com.umc.product.organization.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import com.umc.product.common.BaseEntity;
import com.umc.product.organization.domain.vo.GisuPeriod;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "gisu")
public class Gisu extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long generation;

    @Column(name = "is_active")
    private boolean isActive;

    private Instant recruitingStartAt;
    private Instant recruitingEndAt;

    public void configureRecruiting(Instant start, Instant end, Instant now) {
        if (recruitingStartAt != null && !now.isBefore(recruitingStartAt)
            && start != null && !start.equals(recruitingStartAt)) {
            throw new OrganizationDomainException(OrganizationErrorCode.RECRUITING_START_LOCKED);
        }
        Instant from = start == null ? recruitingStartAt : start;
        Instant until = end == null ? recruitingEndAt : end;
        if (from == null && until == null) {
            return;
        }
        ZoneId korea = ZoneId.of("Asia/Seoul");
        if (from == null || until == null || !from.isBefore(until) || !until.isBefore(getStartAt())
            || ChronoUnit.DAYS.between(from.atZone(korea).toLocalDate(), until.atZone(korea).toLocalDate()) >= 25) {
            throw new OrganizationDomainException(OrganizationErrorCode.INVALID_RECRUITING_PERIOD);
        }
        recruitingStartAt = from;
        recruitingEndAt = until;
    }

    @Embedded
    private GisuPeriod period;

    @Builder(access = AccessLevel.PRIVATE)
    private Gisu(Long generation, GisuPeriod period, boolean isActive) {
        this.generation = generation;
        this.isActive = isActive;
        this.period = period;
    }

    public static Gisu create(Long generation, Instant startAt, Instant endAt, boolean isActive) {
        return new Gisu(generation, GisuPeriod.of(startAt, endAt), isActive);
    }

    public Instant getStartAt() {
        return period.getStartAt();
    }

    public Instant getEndAt() {
        return period.getEndAt();
    }

    public void revise(Long generation, Instant startAt, Instant endAt) {
        this.period = GisuPeriod.of(startAt, endAt);
        this.generation = generation;
    }

    public void active() {
        this.isActive = true;
    }

    public void inactive() {
        this.isActive = false;
    }

    /**
     * 주어진 시점(now)을 기준으로 이 기수에서의 활동일 수를 계산합니다.
     * <p>
     * - now < startAt : 0 (아직 시작 전)
     * <p>
     * - startAt ≤ now < endAt : now - startAt (진행 중인 기수는 현재까지)
     * <p>
     * - now ≥ endAt : endAt - startAt (종료된 기수는 전체 기간)
     */
    public long activityDays(Instant now) {
        Instant start = getStartAt();
        Instant end = getEndAt();
        return GisuActivityDays.calculate(start, end, now);
    }
}
