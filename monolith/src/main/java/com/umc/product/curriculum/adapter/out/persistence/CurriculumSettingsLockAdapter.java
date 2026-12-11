package com.umc.product.curriculum.adapter.out.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.out.CurriculumSettingsLockPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CurriculumSettingsLockAdapter implements CurriculumSettingsLockPort {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void lock(Long gisuId, ChallengerPart part) {
        lock("curriculum-settings:" + gisuId + ":" + part.name());
    }

    @Override
    public void lockActivityPart(Long gisuId, Long partId) {
        lock("curriculum-settings:" + gisuId + ":activity:" + partId);
    }

    private void lock(String key) {
        jdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<Void>) connection -> {
            try (var statement = connection.prepareStatement(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
    }
}
