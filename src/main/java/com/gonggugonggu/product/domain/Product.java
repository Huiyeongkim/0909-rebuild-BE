package com.gonggugonggu.product.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.domain.MemberRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Table(name = "products")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private Member owner;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(name = "regular_price")
    private Long regularPrice;

    @Column(name = "archived_at")
    private Instant archivedAt;

    private Product(Member owner, String name, String description, String category, long regularPrice) {
        if (owner.getRole() != MemberRole.OPERATOR) {
            throw new IllegalStateException("승인된 운영자만 상품을 등록할 수 있습니다.");
        }
        this.owner = owner;
        changeDetails(name, description, category);
        this.regularPrice = positivePrice(regularPrice);
    }

    public static Product create(Member owner, String name, String description, String category, long regularPrice) {
        return new Product(owner, name, description, category, regularPrice);
    }

    public void update(String name, String description, String category, Long regularPrice) {
        if (name == null && description == null && category == null && regularPrice == null) {
            throw new IllegalArgumentException("수정할 항목이 없습니다.");
        }
        if (name != null || description != null || category != null) {
            changeDetails(name == null ? this.name : name,
                    description == null ? this.description : description,
                    category == null ? this.category : category);
        }
        if (regularPrice != null) {
            this.regularPrice = positivePrice(regularPrice);
        }
    }

    private static long positivePrice(long value) {
        if (value < 1) {
            throw new IllegalArgumentException("상품 정가는 양수여야 합니다.");
        }
        return value;
    }

    public void archive(Instant now) {
        if (archivedAt != null) {
            throw new IllegalStateException("이미 보관된 상품입니다.");
        }
        archivedAt = now;
    }

    private void changeDetails(String name, String description, String category) {
        this.name = requiredText(name, 120);
        this.description = requiredText(description, 2000);
        this.category = requiredText(category, 60);
    }

    private static String requiredText(String value, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException("상품 입력 값이 올바르지 않습니다.");
        }
        return value.trim();
    }
}
