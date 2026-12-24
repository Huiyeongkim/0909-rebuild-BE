package com.gonggugonggu.point.service;

import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.point.dto.PointBalanceResponse;
import com.gonggugonggu.point.dto.PointTransactionResponse;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointQueryService {
    private final MemberRepository members;
    private final PointTransactionRepository transactions;

    public PointQueryService(MemberRepository members, PointTransactionRepository transactions) {
        this.members = members;
        this.transactions = transactions;
    }

    @Transactional(readOnly = true)
    public PointBalanceResponse balance(String email) {
        return PointBalanceResponse.from(members.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("회원을 찾을 수 없습니다.")));
    }

    @Transactional(readOnly = true)
    public Page<PointTransactionResponse> transactions(String email, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("페이지 조건이 올바르지 않습니다.");
        }
        return transactions.findByMemberEmail(email, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .map(PointTransactionResponse::from);
    }
}
