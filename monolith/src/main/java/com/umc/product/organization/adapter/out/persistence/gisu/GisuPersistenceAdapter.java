package com.umc.product.organization.adapter.out.persistence.gisu;


import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import com.umc.product.global.persistence.ConstraintViolationInspector;
import com.umc.product.organization.application.port.out.command.SaveGisuPort;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.organization.domain.Gisu;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class GisuPersistenceAdapter implements SaveGisuPort, LoadGisuPort {

    private final GisuJpaRepository gisuJpaRepository;
    private final GisuQueryRepository gisuQueryRepository;

    public Gisu getActiveGisu() {
        return gisuJpaRepository.findByIsActiveTrue().orElseThrow(
            () -> new OrganizationDomainException(OrganizationErrorCode.GISU_IS_ACTIVE_NOT_FOUND));
    }

    @Override
    public Optional<Gisu> findActiveGisu() {
        return gisuJpaRepository.findByIsActiveTrue();
    }

    @Override
    public Optional<Gisu> findActiveGisuWithLock() {
        return gisuJpaRepository.findActiveWithLock();
    }

    @Override
    public Gisu getById(Long gisuId) {
        return gisuJpaRepository.findById(gisuId).orElseThrow(
            () -> new OrganizationDomainException(OrganizationErrorCode.GISU_NOT_FOUND));
    }

    @Override
    public Gisu getByIdForUpdate(Long gisuId) {
        return gisuJpaRepository.findByIdForUpdate(gisuId).orElseThrow(
            () -> new OrganizationDomainException(OrganizationErrorCode.GISU_NOT_FOUND));
    }

    @Override
    public List<Gisu> listByIds(Set<Long> gisuIds) {
        return gisuJpaRepository.findByIdIn(gisuIds);
    }

    @Override
    public List<Gisu> listByGenerations(Set<Long> generations) {
        return gisuJpaRepository.findByGenerationIn(generations);
    }

    @Override
    public List<Gisu> findAll() {
        return gisuJpaRepository.findAllByOrderByGenerationDesc();
    }

    @Override
    public Page<Gisu> findAll(Pageable pageable) {
        return gisuJpaRepository.findAllByOrderByGenerationDesc(pageable);
    }

    @Override
    public Gisu save(Gisu gisu) {
        try {
            return gisuJpaRepository.saveAndFlush(gisu);
        } catch (DataIntegrityViolationException e) {
            if (ConstraintViolationInspector.matches(e, "uk_gisu_generation")) {
                throw new OrganizationDomainException(OrganizationErrorCode.GISU_ALREADY_EXISTS, e);
            }
            throw e;
        }
    }

    @Override
    public boolean existsByGeneration(Long generation) {
        return gisuJpaRepository.existsByGeneration(generation);
    }

    @Override
    public Optional<Gisu> findGisuByDate(Instant targetDate) {
        return gisuQueryRepository.findGisuByDate(targetDate);
    }

    @Override
    public void delete(Gisu gisu) {
        gisuJpaRepository.delete(gisu);
    }
}
