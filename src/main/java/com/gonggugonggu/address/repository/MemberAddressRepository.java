package com.gonggugonggu.address.repository;

import com.gonggugonggu.address.domain.MemberAddress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, Long> {
    List<MemberAddress> findAllByMemberIdOrderByIdAsc(Long memberId);

    List<MemberAddress> findAllByMemberEmailOrderByIdAsc(String email);

    Optional<MemberAddress> findByIdAndMemberEmail(Long id, String email);
}
