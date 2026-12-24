package com.gonggugonggu.product.domain;

import com.gonggugonggu.common.entity.BaseEntity;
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

@Entity
@Table(name = "product_images")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductImage extends BaseEntity {
    public static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductImageKind kind;

    @Column(name = "mime_type", nullable = false, length = 50)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Getter(AccessLevel.NONE)
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] content;

    private ProductImage(Product product, ProductImageKind kind, String mimeType, byte[] content) {
        this.product = product;
        this.kind = kind;
        this.mimeType = mimeType;
        this.sizeBytes = content.length;
        this.content = content.clone();
    }

    public static ProductImage upload(Product product, ProductImageKind kind, byte[] content) {
        if (kind == null || content == null || content.length == 0 || content.length > MAX_SIZE_BYTES) {
            throw new IllegalArgumentException("이미지 크기 또는 유형이 올바르지 않습니다.");
        }
        return new ProductImage(product, kind, detectMimeType(content), content);
    }

    public byte[] content() {
        return content.clone();
    }

    private static String detectMimeType(byte[] bytes) {
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P'
                && bytes[2] == 'N' && bytes[3] == 'G' && bytes[4] == 0x0d
                && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a) {
            return "image/png";
        }
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I'
                && bytes[2] == 'F' && bytes[3] == 'F' && bytes[8] == 'W'
                && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        throw new IllegalArgumentException("JPEG, PNG, WebP 이미지만 업로드할 수 있습니다.");
    }
}
