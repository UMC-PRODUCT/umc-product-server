package com.umc.product.notice.adapter.out.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import com.umc.product.notice.application.port.in.query.dto.NoticeViewerInfo;
import com.umc.product.notice.application.port.out.LoadNoticePort;
import com.umc.product.notice.application.port.out.LoadNoticeReadPort;
import com.umc.product.notice.application.port.out.SaveNoticePort;
import com.umc.product.notice.application.port.out.SaveNoticeReadPort;
import com.umc.product.notice.domain.Notice;
import com.umc.product.notice.domain.NoticeClassification;
import com.umc.product.notice.domain.NoticeRead;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class NoticePersistenceAdapter implements
    LoadNoticePort,
    SaveNoticePort,
    LoadNoticeReadPort,
    SaveNoticeReadPort {

    private final NoticeJpaRepository noticeJpaRepository;
    private final NoticeReadJpaRepository noticeReadJpaRepository;
    private final NoticeQueryRepository noticeQueryRepository;

    @Override
    public Optional<Notice> findNoticeById(Long id) {
        return noticeJpaRepository.findById(id);
    }

    @Override
    public Page<Notice> findNoticesByClassification(NoticeClassification classification,
                                                    NoticeViewerInfo viewerInfo,
                                                    Pageable pageable) {
        return noticeQueryRepository.findByClassification(classification, viewerInfo, pageable);
    }

    @Override
    public Page<Notice> findNoticesByKeyword(String keyword, NoticeClassification noticeClassification,
                                             NoticeViewerInfo viewerInfo, Pageable pageable) {
        return noticeQueryRepository.findByKeyword(keyword, noticeClassification, viewerInfo, pageable);
    }

    @Override
    public Page<Notice> findAllNotices(Pageable pageable) {
        return noticeJpaRepository.findAll(pageable);
    }


    @Override
    public Notice save(Notice notice) {
        return noticeJpaRepository.save(notice);
    }

    @Override
    public void delete(Notice notice) {
        noticeJpaRepository.delete(notice);
    }

    @Override
    public void incrementViewCount(Long noticeId) {
        noticeJpaRepository.incrementViewCount(noticeId);
    }

    @Override
    public void updateUpdatedAt(Long noticeId, Instant updatedAt) {
        noticeJpaRepository.updateUpdatedAt(noticeId, updatedAt);
    }

    @Override
    public boolean tryReserveReminder(Long noticeId, LocalDate reminderDate) {
        return noticeJpaRepository.reserveReminder(noticeId, reminderDate) == 1;
    }

    @Override
    public List<NoticeRead> findNoticeReadByNoticeId(Long noticeId) {
        return noticeReadJpaRepository.findAllByNoticeId(noticeId);
    }

    @Override
    public Set<Long> listReadChallengerIds(Long noticeId, Set<Long> challengerIds) {
        return noticeReadJpaRepository.listReadChallengerIds(noticeId, challengerIds);
    }

    @Override
    public List<Long> findUnreadChallengerIdByNoticeId(Long noticeId) {
        return noticeQueryRepository.findUnreadChallengerIdByNoticeId(noticeId);
    }

    @Override
    public boolean existsRead(Long noticeId, Long challengerId) {
        return noticeReadJpaRepository.existsByNoticeIdAndChallengerId(noticeId, challengerId);
    }

    @Override
    public long countReadsByNoticeId(Long noticeId) {
        return noticeReadJpaRepository.countByNoticeId(noticeId);
    }

    @Override
    public Map<Long, Long> countReadsByNoticeIds(List<Long> noticeIds) {
        return noticeQueryRepository.countReadsByNoticeIds(noticeIds);
    }

    @Override
    public long countReadsByChallengerIdIn(Long noticeId, Collection<Long> challengerIds) {
        return noticeReadJpaRepository.countByNoticeIdAndChallengerIdIn(noticeId, challengerIds);
    }

    @Override
    public void recordReadIfAbsent(Long noticeId, Long challengerId) {
        noticeReadJpaRepository.insertIfAbsent(noticeId, challengerId);
    }

    @Override
    public void deleteRead(NoticeRead noticeRead) {
        noticeReadJpaRepository.delete(noticeRead);
    }

    @Override
    public void deleteAllByNoticeId(Long noticeId) {
        noticeReadJpaRepository.deleteAllByNoticeId(noticeId);
    }
}
