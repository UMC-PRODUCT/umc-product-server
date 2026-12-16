package com.umc.product.test.application.service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import net.datafaker.Faker;

import com.umc.product.member.application.port.in.command.dto.EmailRegisterMemberCommand;
import com.umc.product.member.application.port.in.command.dto.TermConsents;
import com.umc.product.member.domain.NicknamePolicy;
import com.umc.product.term.application.port.in.query.GetTermUseCase;

import lombok.RequiredArgsConstructor;

/**
 * datafaker 를 사용해 test 도메인 시딩용 더미 이메일 회원 Command 를 생성한다. ADR-017 참조.
 * <p>
 * email 은 sequence 번호로 고정해 멱등성과 유일성을 동시에 만족시킨다. 모든 더미 회원은
 * 같은 비밀번호({@link SeedProperties#defaultPassword()})를 사용한다.
 * <p>
 * <b>약관 동의 캐싱</b>: 시딩은 N 명을 한 번에 만들기 때문에 매 멤버마다
 * {@code GetTermUseCase.getRequiredTermIds()} 를 호출하면 N 회 SELECT 가 발생한다. 호출자가
 * {@link #snapshotMandatoryConsents()} 로 1 회만 조회하고 그 결과를
 * {@link #nextEmailCommandWithSchool(long, Long, List)} 의 인자로 재사용하면 약관 조회 횟수가 1 회로 줄어든다.
 */
@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DummyMemberFactory {

    private static final int HANGUL_SYLLABLE_COUNT = '힣' - '가' + 1;

    private final SeedProperties properties;
    private final GetTermUseCase getTermUseCase;

    private final Faker faker = new Faker(Locale.KOREAN);

    /**
     * 현재 활성 필수 약관 전체에 대해 isAgreed=true 인 동의 목록 스냅샷을 만든다.
     * 시딩 호출 1 회당 1 번만 호출해 후속 {@code next*} 메서드에 인자로 넘기면
     * 약관 조회 SELECT 가 N → 1 회로 감소한다.
     */
    public List<TermConsents> snapshotMandatoryConsents() {
        Set<Long> requiredTermIds = getTermUseCase.getRequiredTermIds();
        return requiredTermIds.stream()
            .map(termId -> TermConsents.builder().termId(termId).isAgreed(true).build())
            .toList();
    }

    public EmailRegisterMemberCommand nextEmailCommandWithSchool(
        long sequence, Long schoolId, List<TermConsents> termConsents
    ) {
        String email = "alpha_user_%04d@%s".formatted(sequence, properties.emailDomain());
        return EmailRegisterMemberCommand.builder()
            .rawPassword(properties.defaultPassword())
            .name(faker.name().fullName())
            .nickname(nicknameFromSequence(sequence))
            .email(email)
            .schoolId(schoolId)
            .termConsents(termConsents)
            .build();
    }

    /**
     * 이메일 앞부분과 이름을 호출자가 정하는 더미 회원 Command. 닉네임은 시퀀스로 만든다.
     * 리크루팅 지원서 이름에는 공백을 쓸 수 없어(RECRUITING-0308) datafaker 이름 대신 정한 이름을 받는다.
     */
    public EmailRegisterMemberCommand emailCommand(
        String emailLocalPart, String name, long nicknameSequence, Long schoolId, List<TermConsents> termConsents
    ) {
        return EmailRegisterMemberCommand.builder()
            .rawPassword(properties.defaultPassword())
            .name(name)
            .nickname(nicknameFromSequence(nicknameSequence))
            .email("%s@%s".formatted(emailLocalPart, properties.emailDomain()))
            .schoolId(schoolId)
            .termConsents(termConsents)
            .build();
    }

    /**
     * 시퀀스를 한글 4자로 표현해 신규 가입 규칙과 시딩 닉네임의 유일성을 함께 지킨다.
     */
    private String nicknameFromSequence(long sequence) {
        if (sequence < 0) {
            throw new IllegalArgumentException("닉네임 시퀀스는 0 이상이어야 합니다.");
        }
        char[] nickname = new char[NicknamePolicy.MAX_LENGTH];
        long remaining = sequence;
        for (int index = nickname.length - 1; index >= 0; index--) {
            nickname[index] = (char) ('가' + remaining % HANGUL_SYLLABLE_COUNT);
            remaining /= HANGUL_SYLLABLE_COUNT;
        }
        if (remaining != 0) {
            throw new IllegalArgumentException("닉네임 시퀀스가 한글 4자로 표현 가능한 범위를 초과했습니다.");
        }
        return String.valueOf(nickname);
    }
}
