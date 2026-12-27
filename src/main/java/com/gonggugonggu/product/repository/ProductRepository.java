package com.gonggugonggu.product.repository;

import com.gonggugonggu.product.domain.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findAllByOwnerEmailAndArchivedAtIsNullOrderByCreatedAtDescIdDesc(String email);

    Optional<Product> findByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);
}
