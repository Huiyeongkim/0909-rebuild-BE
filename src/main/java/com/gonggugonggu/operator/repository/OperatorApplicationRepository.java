package com.gonggugonggu.operator.repository;

import com.gonggugonggu.operator.domain.OperatorApplication;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface OperatorApplicationRepository extends JpaRepository<OperatorApplication, Long> {
    boolean existsByMemberId(Long memberId);

    Optional<OperatorApplication> findByMemberEmail(String email);

    @EntityGraph(attributePaths = "member")
    List<OperatorApplication> findAllByOrderByCreatedAtDescIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OperatorApplication> findWithLockById(Long id);
}
