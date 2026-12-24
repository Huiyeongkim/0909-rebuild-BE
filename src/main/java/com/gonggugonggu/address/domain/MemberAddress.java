package com.gonggugonggu.address.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.member.domain.Member;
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

@Entity
@Table(name = "member_addresses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberAddress extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "recipient_name", nullable = false, length = 100)
    private String recipientName;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(name = "address_line1", nullable = false, length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    @Column(name = "is_default", nullable = false)
    private boolean defaultAddress;

    private MemberAddress(Member member, String recipientName, String phone, String postalCode,
                          String addressLine1, String addressLine2, boolean defaultAddress) {
        this.member = member;
        changeDetails(recipientName, phone, postalCode, addressLine1, addressLine2);
        this.defaultAddress = defaultAddress;
    }

    public static MemberAddress create(Member member, String recipientName, String phone, String postalCode,
                                       String addressLine1, String addressLine2, boolean defaultAddress) {
        return new MemberAddress(member, recipientName, phone, postalCode, addressLine1, addressLine2, defaultAddress);
    }

    public void update(String recipientName, String phone, String postalCode,
                       String addressLine1, String addressLine2) {
        changeDetails(recipientName == null ? this.recipientName : recipientName,
                phone == null ? this.phone : phone,
                postalCode == null ? this.postalCode : postalCode,
                addressLine1 == null ? this.addressLine1 : addressLine1,
                addressLine2 == null ? this.addressLine2 : addressLine2);
    }

    public void selectAsDefault() {
        defaultAddress = true;
    }

    public void clearDefault() {
        defaultAddress = false;
    }

    private void changeDetails(String recipientName, String phone, String postalCode,
                               String addressLine1, String addressLine2) {
        this.recipientName = required(recipientName, 100);
        this.phone = required(phone, 30);
        this.postalCode = required(postalCode, 20);
        this.addressLine1 = required(addressLine1, 255);
        this.addressLine2 = optional(addressLine2, 255);
    }

    private static String required(String value, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException("배송지 입력 값이 올바르지 않습니다.");
        }
        return value.trim();
    }

    private static String optional(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.trim().length() > maxLength) {
            throw new IllegalArgumentException("배송지 입력 값이 올바르지 않습니다.");
        }
        return value.trim();
    }
}
