package com.umc.product.notice.application.service.query;


import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.form.application.port.in.query.GetVoteUseCase;
import com.umc.product.form.application.port.in.query.dto.VoteInfo;
import com.umc.product.form.application.port.in.query.dto.VoteParticipantsInfo;
import com.umc.product.member.application.port.in.query.GetMemberDisplayProfilesUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberDisplayProfileInfo;
import com.umc.product.notice.application.port.in.query.GetNoticeContentUseCase;
import com.umc.product.notice.application.port.in.query.dto.NoticeImageInfo;
import com.umc.product.notice.application.port.in.query.dto.NoticeLinkInfo;
import com.umc.product.notice.application.port.in.query.dto.NoticeVoteInfo;
import com.umc.product.notice.application.port.in.query.dto.NoticeVoteParticipantsInfo;
import com.umc.product.notice.application.port.out.LoadNoticeImagePort;
import com.umc.product.notice.application.port.out.LoadNoticeLinkPort;
import com.umc.product.notice.application.port.out.LoadNoticeVotePort;
import com.umc.product.notice.domain.NoticeImage;
import com.umc.product.notice.domain.NoticeLink;
import com.umc.product.notice.domain.NoticeVote;
import com.umc.product.notice.domain.exception.NoticeDomainException;
import com.umc.product.notice.domain.exception.NoticeErrorCode;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NoticeContentQueryService implements GetNoticeContentUseCase {

    private final LoadNoticeVotePort loadNoticeVotePort;
    private final LoadNoticeImagePort loadNoticeImagePort;
    private final LoadNoticeLinkPort loadNoticeLinkPort;
    private final GetFileUseCase getFileUseCase;
    private final GetVoteUseCase getVoteUseCase;
    private final GetMemberDisplayProfilesUseCase getMemberDisplayProfilesUseCase;
    private final Clock clock;

    @Override
    public List<NoticeLinkInfo> findLinkByNoticeId(Long noticeId) {

        List<NoticeLink> links = loadNoticeLinkPort.findLinksByNoticeId(noticeId);
        return links.stream()
            .sorted(Comparator.comparing(NoticeLink::getDisplayOrder))
            .map(link -> new NoticeLinkInfo(
                link.getId(),
                link.getLink(),
                link.getDisplayOrder()
            ))
            .toList();
    }

    @Override
    public NoticeVoteInfo findVoteByNoticeId(Long noticeId, Long memberId) {
        NoticeVote vote = loadNoticeVotePort.findVoteByNoticeId(noticeId).orElse(null);
        if (vote == null) {
            return null;
        }

        VoteInfo formInfo = getVoteUseCase.getVoteInfo(vote.getVoteId(), memberId);
        if (formInfo == null) {
            return null;
        }

        List<NoticeVoteInfo.VoteOptionInfo> options = formInfo.options().stream()
            .map(opt -> new NoticeVoteInfo.VoteOptionInfo(
                opt.optionId(),
                opt.content(),
                opt.voteCount(),
                opt.voteRate(),
                opt.selectedMemberIds()
            ))
            .toList();

        return new NoticeVoteInfo(
            formInfo.formId(),
            formInfo.title(),
            formInfo.isAnonymous(),
            formInfo.allowMultipleChoice(),
            vote.getOpenStatus(clock.instant()),
            vote.getStartsAt(),
            vote.getEndsAtExclusive(),
            formInfo.totalParticipants(),
            options,
            formInfo.mySelectedOptionIds()
        );
    }

    @Override
    public NoticeVoteParticipantsInfo getVoteParticipants(Long noticeId, Long optionId) {
        NoticeVote vote = loadNoticeVotePort.findVoteByNoticeId(noticeId)
            .orElseThrow(() -> new NoticeDomainException(NoticeErrorCode.NOTICE_VOTE_NOT_FOUND));
        VoteParticipantsInfo voteParticipants = getVoteUseCase.getVoteParticipants(vote.getVoteId(), optionId);
        if (voteParticipants.isAnonymous()) {
            throw new NoticeDomainException(NoticeErrorCode.NO_READ_PERMISSION, "익명 투표의 참여자 명단은 조회할 수 없어요.");
        }

        Set<Long> memberIds = voteParticipants.options().stream()
            .flatMap(option -> option.selectedMemberIds().stream())
            .collect(Collectors.toSet());
        Map<Long, MemberDisplayProfileInfo> profiles =
            getMemberDisplayProfilesUseCase.findDisplayProfilesByIds(memberIds);

        List<NoticeVoteParticipantsInfo.OptionInfo> options = voteParticipants.options().stream()
            .map(option -> new NoticeVoteParticipantsInfo.OptionInfo(option.optionId(), option.content(),
                option.selectedMemberIds().stream().map(profiles::get).filter(Objects::nonNull).toList()))
            .toList();
        return new NoticeVoteParticipantsInfo(options);
    }

    @Override
    public List<NoticeImageInfo> findImageByNoticeId(Long noticeId) {
        List<NoticeImage> images = loadNoticeImagePort.findImagesByNoticeId(noticeId);

        List<String> imageIds = images.stream()
            .map(NoticeImage::getImageId)
            .toList();

        Map<String, String> fileLinks = getFileUseCase.getFileLinks(imageIds);

        return images.stream()
            .sorted(Comparator.comparing(NoticeImage::getDisplayOrder))
            .map(image -> new NoticeImageInfo(
                image.getId(),
                image.getImageId(),
                fileLinks.get(image.getImageId()),
                image.getDisplayOrder()
            ))
            .toList();
    }
}
