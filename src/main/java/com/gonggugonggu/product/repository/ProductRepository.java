package com.gonggugonggu.product.repository;

import com.gonggugonggu.product.domain.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockById(Long id);

    @Query("select p from Product p where p.salePublishedAt is not null and p.archivedAt is null "
            + "and (:saleStatus is null "
            + "or (:saleStatus = 'SELLING' and p.saleEnabled = true and p.stockQuantity > p.reservedQuantity) "
            + "or (:saleStatus = 'SOLD_OUT' and p.saleEnabled = true and p.stockQuantity <= p.reservedQuantity) "
            + "or (:saleStatus = 'PAUSED' and p.saleEnabled = false))")
    Page<Product> searchPublished(@Param("saleStatus") String saleStatus, Pageable pageable);

    Optional<Product> findByIdAndSalePublishedAtIsNotNullAndArchivedAtIsNull(Long id);

    List<Product> findAllByOwnerEmailAndArchivedAtIsNullOrderByCreatedAtDescIdDesc(String email);

    Optional<Product> findByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(Long id, String email);
}
