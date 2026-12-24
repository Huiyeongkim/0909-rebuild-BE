package com.gonggugonggu.point.dto;

import com.gonggugonggu.member.domain.Member;

public record PointBalanceResponse(long balance, long availablePoints, long reservedPoints) {
    public static PointBalanceResponse from(Member member) {
        return new PointBalanceResponse(member.getPointBalance(),
                Math.max(0, member.getPointBalance() - member.getReservedPoints()),
                member.getReservedPoints());
    }
}
