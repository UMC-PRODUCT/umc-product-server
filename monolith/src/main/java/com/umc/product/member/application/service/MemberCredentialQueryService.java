package com.umc.product.member.application.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.member.application.port.in.query.GetMemberCredentialUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberCredentialInfo;
import com.umc.product.member.application.port.in.query.dto.PasswordResetAccountInfo;
import com.umc.product.member.application.port.out.LoadMemberPort;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberCredentialQueryService implements GetMemberCredentialUseCase {

    private final LoadMemberPort loadMemberPort;

    @Override
    public Optional<PasswordResetAccountInfo> findPasswordResetAccountByNameAndEmail(String name, String email) {
        return loadMemberPort.findByEmail(email)
            .filter(member -> member.getName().equals(name))
            .map(member -> new PasswordResetAccountInfo(member.getId(), member.hasCredential()));
    }

    @Override
    public Optional<MemberCredentialInfo> findCredentialByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return loadMemberPort.findByEmail(email)
            // 자격증명이 미등록된 (비밀번호가 없는) 회원은 무시
            .filter(member -> member.getPasswordHash() != null)
            .map(MemberCredentialInfo::from);
    }

    @Override
    public Optional<MemberCredentialInfo> findCredentialByMemberId(Long memberId) {
        if (memberId == null) {
            return Optional.empty();
        }
        return loadMemberPort.findById(memberId)
            .filter(member -> member.getPasswordHash() != null)
            .map(MemberCredentialInfo::from);
    }

    @Override
    public boolean existsByEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        return loadMemberPort.existsByEmail(email);
    }
}
