package com.gonggugonggu.product.repository;

import com.gonggugonggu.product.domain.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockById(Long id);

    Page<Product> findBySalePublishedAtIsNotNullAndArchivedAtIsNull(
            Pageable pageable);

    Optional<Product> findByIdAndSalePublishedAtIsNotNullAndArchivedAtIsNull(Long id);

    List<Product> findAllByOwnerEmailAndArchivedAtIsNullOrderByCreatedAtDescIdDesc(String email);

    Optional<Product> findByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);
}
