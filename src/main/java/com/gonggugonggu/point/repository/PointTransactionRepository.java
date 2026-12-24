package com.gonggugonggu.point.repository;

import com.gonggugonggu.point.domain.PointTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PointTransactionRepository extends JpaRepository<PointTransaction, Long> {
    Page<PointTransaction> findByMemberEmail(String email, Pageable pageable);

    Optional<PointTransaction> findByEventKey(String eventKey);
}
