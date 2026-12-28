package com.gonggugonggu.order.repository;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.ShipmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    @EntityGraph(attributePaths = "groupBuy")
    Optional<Order> findByMemberEmailAndIdempotencyKey(String email, String key);

    @EntityGraph(attributePaths = "groupBuy")
    Optional<Order> findByIdAndMemberEmail(Long id, String email);

    @EntityGraph(attributePaths = "groupBuy")
    Page<Order> findByMemberEmail(String email, Pageable pageable);

    @EntityGraph(attributePaths = "groupBuy")
    @Query("select o from PurchaseOrder o left join o.groupBuy g "
            + "where ((:groupBuyId is null and o.orderType = com.gonggugonggu.order.domain.OrderType.DIRECT) "
            + "or g.id = :groupBuyId) "
            + "and o.product.owner.email = :email "
            + "and (:orderId is null or o.id = :orderId) "
            + "and (:status is null or o.status = :status)")
    Page<Order> searchOwned(@Param("email") String email, @Param("groupBuyId") Long groupBuyId,
                            @Param("orderId") Long orderId, @Param("status") OrderStatus status,
                            Pageable pageable);

    @EntityGraph(attributePaths = "groupBuy")
    @Query("select o from PurchaseOrder o left join o.groupBuy g "
            + "where ((:groupBuyId is null and o.orderType = com.gonggugonggu.order.domain.OrderType.DIRECT) "
            + "or g.id = :groupBuyId) "
            + "and o.product.owner.email = :email "
            + "and (o.orderType = com.gonggugonggu.order.domain.OrderType.DIRECT or g.status = com.gonggugonggu.groupbuy.domain.GroupBuyStatus.SUCCEEDED) "
            + "and o.status = com.gonggugonggu.order.domain.OrderStatus.PAID "
            + "and o.shipmentStatus = com.gonggugonggu.order.domain.ShipmentStatus.DELIVERED "
            + "and o.deliveredAt < :cutoff "
            + "and (o.returnStatus is null "
            + "or o.returnStatus = com.gonggugonggu.order.domain.OrderReturnStatus.REJECTED)")
    Page<Order> findSettlementCandidates(@Param("email") String email,
            @Param("groupBuyId") Long groupBuyId, @Param("cutoff") Instant cutoff,
            Pageable pageable);

    @EntityGraph(attributePaths = "groupBuy")
    @Query("select o from PurchaseOrder o left join o.groupBuy g "
            + "where ((:groupBuyId is null and o.orderType = com.gonggugonggu.order.domain.OrderType.DIRECT) "
            + "or g.id = :groupBuyId) "
            + "and o.product.owner.email = :email "
            + "and o.status = com.gonggugonggu.order.domain.OrderStatus.CANCELLED "
            + "and o.cancellationCompletedAt is not null "
            + "and o.refundPolicyId = 'FULL_REFUND_V1' "
            + "and (o.refundPointAmount > 0 or o.refundTossAmount > 0)")
    Page<Order> findRefundExclusions(@Param("email") String email,
                                     @Param("groupBuyId") Long groupBuyId, Pageable pageable);

    @Query("select o.id from PurchaseOrder o where o.status = :status "
            + "and o.nextRecoveryAttemptAt <= :now order by o.nextRecoveryAttemptAt, o.id")
    List<Long> findDueRecoveryIds(@Param("status") OrderStatus status, @Param("now") Instant now,
                                  Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PurchaseOrder o where o.id = :id")
    Optional<Order> findWithLockById(@Param("id") Long id);

    @EntityGraph(attributePaths = "groupBuy")
    @Query("select o from PurchaseOrder o where o.status = :cancelling "
            + "or (o.status = :pending and o.paymentExpiresAt <= :now)")
    Page<Order> findUnresolved(@Param("cancelling") OrderStatus cancelling,
                               @Param("pending") OrderStatus pending,
                               @Param("now") Instant now, Pageable pageable);

    long countByGroupBuyIdAndStatus(Long groupBuyId, OrderStatus status);

    @Query("select o.id from PurchaseOrder o where o.groupBuy.status = :groupStatus "
            + "and o.status = :orderStatus order by o.id")
    List<Long> findIdsByGroupBuyStatusAndOrderStatus(@Param("groupStatus") GroupBuyStatus groupStatus,
            @Param("orderStatus") OrderStatus orderStatus, Pageable pageable);

    List<Order> findByGroupBuyIdAndStatus(Long groupBuyId, OrderStatus status);

    @Query("select o.id from PurchaseOrder o where o.shipmentStatus in :statuses "
            + "and o.nextShipmentTransitionAt <= :now order by o.nextShipmentTransitionAt")
    List<Long> findDueShipmentIds(@Param("statuses") List<ShipmentStatus> statuses,
                                  @Param("now") Instant now, Pageable pageable);
}
