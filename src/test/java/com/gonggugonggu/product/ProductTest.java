package com.gonggugonggu.product;

import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImage;
import com.gonggugonggu.product.domain.ProductImageKind;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {
    @Test
    void validatesOwnerAndPartialUpdates() {
        Member member = Member.register("owner@example.com", "hash");
        assertThatThrownBy(() -> Product.create(member, "상품", "설명", "생활", 15000))
                .isInstanceOf(IllegalStateException.class);

        member.approveOperator();
        Product product = Product.create(member, " 상품 ", " 설명 ", " 생활 ", 15000);
        assertThat(product.getName()).isEqualTo("상품");
        assertThat(product.getRegularPrice()).isEqualTo(15000);

        product.update("새 상품", null, null, null);
        assertThat(product.getName()).isEqualTo("새 상품");
        assertThat(product.getDescription()).isEqualTo("설명");
        product.update(null, null, null, 16000L);
        assertThat(product.getRegularPrice()).isEqualTo(16000);
        assertThatThrownBy(() -> product.update(null, null, null, 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.update(null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> product.update(" ", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Product.create(member, "상품", "설명", "생활", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsOnlySupportedImageSignaturesAndSize() {
        Member member = Member.register("owner@example.com", "hash");
        member.approveOperator();
        Product product = Product.create(member, "상품", "설명", "생활", 15000);
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        ProductImage image = ProductImage.upload(product, ProductImageKind.THUMBNAIL, png);

        assertThat(image.getMimeType()).isEqualTo("image/png");
        assertThat(ProductImage.upload(product, ProductImageKind.DETAIL,
                new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1}).getMimeType())
                .isEqualTo("image/jpeg");
        assertThat(ProductImage.upload(product, ProductImageKind.DETAIL,
                new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}).getMimeType())
                .isEqualTo("image/webp");
        png[8] = 2;
        assertThat(image.content()[8]).isEqualTo((byte) 1);
        assertThatThrownBy(() -> ProductImage.upload(product, ProductImageKind.DETAIL, new byte[]{1, 2, 3}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProductImage.upload(product, ProductImageKind.DETAIL,
                new byte[ProductImage.MAX_SIZE_BYTES + 1])).isInstanceOf(IllegalArgumentException.class);
    }
}
