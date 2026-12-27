package com.gonggugonggu.groupbuy.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.product.domain.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "group_buys")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupBuy extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "unit_price", nullable = false)
    private long unitPrice;

    @Column(name = "target_quantity", nullable = false)
    private int targetQuantity;

    @Column(name = "max_quantity", nullable = false)
    private int maxQuantity;

    @Column(name = "paid_quantity", nullable = false)
    private int paidQuantity;

    @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity;

    @Column(name = "final_paid_quantity")
    private Integer finalPaidQuantity;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GroupBuyStatus status;

    private GroupBuy(Product product, String title, long unitPrice, int targetQuantity,
                     int maxQuantity, Instant startsAt, Instant endsAt) {
        this.product = product;
        changeDetails(title, unitPrice, targetQuantity, maxQuantity, startsAt, endsAt);
        this.status = GroupBuyStatus.DRAFT;
    }

    public static GroupBuy draft(Product product, String title, long unitPrice, int targetQuantity,
                                 int maxQuantity, Instant startsAt, Instant endsAt) {
        return new GroupBuy(product, title, unitPrice, targetQuantity, maxQuantity, startsAt, endsAt);
    }

    public void update(String title, Long unitPrice, Integer targetQuantity,
                       Integer maxQuantity, Instant startsAt, Instant endsAt) {
        if (status != GroupBuyStatus.DRAFT && status != GroupBuyStatus.SCHEDULED) {
            throw new IllegalStateException("공개된 공동구매는 수정할 수 없습니다.");
        }
        if (title == null && unitPrice == null && targetQuantity == null && maxQuantity == null
                && startsAt == null && endsAt == null) {
            throw new IllegalArgumentException("수정할 항목이 없습니다.");
        }
        if (status == GroupBuyStatus.SCHEDULED
                && (!onHour(startsAt == null ? this.startsAt : startsAt)
                || !onHour(endsAt == null ? this.endsAt : endsAt))) {
            throw new IllegalArgumentException("예약 공동구매의 시작과 마감은 매시 정각이어야 합니다.");
        }
        changeDetails(title == null ? this.title : title, unitPrice == null ? this.unitPrice : unitPrice,
                targetQuantity == null ? this.targetQuantity : targetQuantity,
                maxQuantity == null ? this.maxQuantity : maxQuantity,
                startsAt == null ? this.startsAt : startsAt, endsAt == null ? this.endsAt : endsAt);
    }

    public void schedule(Instant now, boolean hasThumbnail) {
        if (status != GroupBuyStatus.DRAFT || !hasThumbnail || !now.isBefore(startsAt)
                || !onHour(startsAt) || !onHour(endsAt)) {
            throw new IllegalStateException("공동구매 예약 조건을 확인해 주세요.");
        }
        status = GroupBuyStatus.SCHEDULED;
    }

    public void resetMissedSchedule(Instant now) {
        if (status == GroupBuyStatus.SCHEDULED && !now.isBefore(endsAt)) {
            status = GroupBuyStatus.DRAFT;
        }
    }

    public void deleteBeforeOpening() {
        if (status != GroupBuyStatus.DRAFT && status != GroupBuyStatus.SCHEDULED) {
            throw new IllegalStateException("공개된 공동구매는 삭제할 수 없습니다.");
        }
    }

    public void open(Instant now, boolean hasThumbnail) {
        if (status != GroupBuyStatus.DRAFT && status != GroupBuyStatus.SCHEDULED) {
            throw new IllegalStateException("초안 또는 예약 공동구매만 공개할 수 있습니다.");
        }
        if (!hasThumbnail) {
            throw new IllegalStateException("대표 이미지가 있어야 공개할 수 있습니다.");
        }
        if (now.isBefore(startsAt) || !now.isBefore(endsAt)) {
            throw new IllegalStateException("모집 기간에만 공개할 수 있습니다.");
        }
        status = GroupBuyStatus.OPEN;
    }

    public void reserve(int quantity, Instant now) {
        if (quantity < 1 || status != GroupBuyStatus.OPEN
                || now.isBefore(startsAt) || !now.isBefore(endsAt)) {
            throw new IllegalStateException("모집 중인 공동구매가 아닙니다.");
        }
        if ((long) paidQuantity + reservedQuantity + quantity > maxQuantity) {
            throw new IllegalStateException("최대 판매 수량을 초과합니다.");
        }
        reservedQuantity = Math.addExact(reservedQuantity, quantity);
    }

    public void confirmReservation(int quantity) {
        if (quantity < 1 || reservedQuantity < quantity) {
            throw new IllegalStateException("확보 수량이 올바르지 않습니다.");
        }
        reservedQuantity -= quantity;
        paidQuantity = Math.addExact(paidQuantity, quantity);
    }

    public void releaseReservation(int quantity) {
        if (quantity < 1 || reservedQuantity < quantity) {
            throw new IllegalStateException("확보 수량이 올바르지 않습니다.");
        }
        reservedQuantity -= quantity;
    }

    public void startClosing(Instant now) {
        if (status != GroupBuyStatus.OPEN || now.isBefore(endsAt)) {
            throw new IllegalStateException("마감할 공동구매가 아닙니다.");
        }
        status = GroupBuyStatus.CLOSING;
    }

    public void finishClosing() {
        if (status != GroupBuyStatus.CLOSING || reservedQuantity != 0) {
            throw new IllegalStateException("결제 정리가 끝나지 않았습니다.");
        }
        finalPaidQuantity = paidQuantity;
        status = paidQuantity >= targetQuantity ? GroupBuyStatus.SUCCEEDED : GroupBuyStatus.FAILED;
    }

    private void changeDetails(String title, long unitPrice, int targetQuantity,
                               int maxQuantity, Instant startsAt, Instant endsAt) {
        if (title == null || title.isBlank() || title.trim().length() > 120 || unitPrice <= 0
                || targetQuantity < 1 || maxQuantity < targetQuantity || startsAt == null
                || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("공동구매 입력 값이 올바르지 않습니다.");
        }
        this.title = title.trim();
        this.unitPrice = unitPrice;
        this.targetQuantity = targetQuantity;
        this.maxQuantity = maxQuantity;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    private boolean onHour(Instant time) {
        return time.equals(time.truncatedTo(ChronoUnit.HOURS));
    }
}
