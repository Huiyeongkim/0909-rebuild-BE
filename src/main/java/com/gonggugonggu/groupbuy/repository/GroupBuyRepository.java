package com.gonggugonggu.groupbuy.repository;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface GroupBuyRepository extends JpaRepository<GroupBuy, Long> {
    @Query("select g.product.id from GroupBuy g where g.id = :id")
    Optional<Long> findProductIdById(@Param("id") Long id);

    @EntityGraph(attributePaths = "product")
    List<GroupBuy> findAllByProductOwnerEmailOrderByCreatedAtDescIdDesc(String email);

    @EntityGraph(attributePaths = "product")
    Optional<GroupBuy> findByIdAndProductOwnerEmail(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GroupBuy g where g.id = :id and g.product.owner.email = :email")
    Optional<GroupBuy> findOwnedWithLock(@Param("id") Long id, @Param("email") String email);

    @EntityGraph(attributePaths = "product")
    @Query("select g from GroupBuy g where g.status <> :draft "
            + "and (:status is null or g.status = :status) "
            + "and (:phase is null "
            + "or (:phase = 'UPCOMING' and g.status = com.gonggugonggu.groupbuy.domain.GroupBuyStatus.SCHEDULED) "
            + "or (:phase = 'ONGOING' and g.status = com.gonggugonggu.groupbuy.domain.GroupBuyStatus.OPEN and g.endsAt > :now) "
            + "or (:phase = 'CLOSED' and (g.status in (com.gonggugonggu.groupbuy.domain.GroupBuyStatus.CLOSING, "
            + "com.gonggugonggu.groupbuy.domain.GroupBuyStatus.SUCCEEDED, com.gonggugonggu.groupbuy.domain.GroupBuyStatus.FAILED) "
            + "or (g.status = com.gonggugonggu.groupbuy.domain.GroupBuyStatus.OPEN and g.endsAt <= :now)))) "
            + "and (:productId is null or g.product.id = :productId) "
            + "and (:q is null or lower(g.title) like lower(concat('%', :q, '%'))) "
            + "order by case when :productId is not null "
            + "and g.status = com.gonggugonggu.groupbuy.domain.GroupBuyStatus.OPEN "
            + "and g.endsAt > :now then 0 else 1 end, g.createdAt desc, g.id desc")
    Page<GroupBuy> searchPublished(@Param("draft") GroupBuyStatus draft,
                                   @Param("status") GroupBuyStatus status,
                                   @Param("q") String q, @Param("productId") Long productId,
                                   @Param("phase") String phase, @Param("now") Instant now, Pageable pageable);

    @EntityGraph(attributePaths = "product")
    @Query("select g from GroupBuy g where g.id = :id and g.status <> :draft")
    Optional<GroupBuy> findPublishedById(@Param("id") Long id, @Param("draft") GroupBuyStatus draft);

    boolean existsByProductIdAndStatusIn(Long productId, List<GroupBuyStatus> statuses);
    boolean existsByProductIdAndStatus(Long productId, GroupBuyStatus status);
    List<GroupBuy> findAllByProductId(Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GroupBuy g where g.id = :id")
    Optional<GroupBuy> findWithLockById(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update GroupBuy g set g.paidQuantity = g.paidQuantity - :quantity, g.updatedAt = :now "
            + "where g.id = :id and :quantity > 0 and g.paidQuantity >= :quantity")
    int decreasePaidQuantityIfEnough(@Param("id") Long id, @Param("quantity") int quantity,
                                     @Param("now") Instant now);

    @Query("select g.id from GroupBuy g where g.status = :status and g.endsAt <= :now order by g.endsAt")
    List<Long> findDueIds(@Param("status") GroupBuyStatus status, @Param("now") Instant now,
                          Pageable pageable);

    @Query("select g.id from GroupBuy g where g.status = :status and g.startsAt <= :now "
            + "and g.id > :afterId order by g.id")
    List<Long> findDueStartIdsAfter(@Param("status") GroupBuyStatus status, @Param("now") Instant now,
                                    @Param("afterId") long afterId, Pageable pageable);

    @Query("select g.id from GroupBuy g where g.status = :status order by g.endsAt")
    List<Long> findIdsByStatus(@Param("status") GroupBuyStatus status, Pageable pageable);
}
