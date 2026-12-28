package com.gonggugonggu.groupbuy.dto;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.repository.ProductImageReference;

import java.time.Instant;
import java.util.List;

public record GroupBuyResponse(Long id, Long productId, String productName, String productDescription,
                               String category, String title, long unitPrice, int targetQuantity,
                               int maxQuantity, int paidQuantity, Integer finalPaidQuantity, int availableQuantity,
                               Instant startsAt, Instant endsAt, GroupBuyStatus status,
                               String thumbnailUrl, List<String> detailImageUrls,
                               Instant createdAt, Instant updatedAt, Long regularPrice, Long salePrice,
                               boolean productDetailAvailable) {
    public static GroupBuyResponse from(GroupBuy groupBuy, List<ProductImageReference> images) {
        Product product = groupBuy.getProduct();
        boolean productDetailAvailable = product.getSalePublishedAt() != null && product.getArchivedAt() == null;
        String thumbnailUrl = images.stream().filter(image -> image.kind() == ProductImageKind.THUMBNAIL)
                .findFirst().map(image -> imageUrl(groupBuy.getId(), image.id())).orElse(null);
        List<String> detailImageUrls = images.stream()
                .filter(image -> image.kind() == ProductImageKind.DETAIL)
                .map(image -> imageUrl(groupBuy.getId(), image.id())).toList();
        return new GroupBuyResponse(groupBuy.getId(), groupBuy.getProduct().getId(),
                groupBuy.getProduct().getName(), groupBuy.getProduct().getDescription(),
                groupBuy.getProduct().getCategory(), groupBuy.getTitle(), groupBuy.getUnitPrice(),
                groupBuy.getTargetQuantity(), groupBuy.getMaxQuantity(), groupBuy.getPaidQuantity(),
                groupBuy.getFinalPaidQuantity(), Math.max(0, Math.min(groupBuy.getProduct().availableQuantity(),
                        groupBuy.getMaxQuantity() - groupBuy.getPaidQuantity() - groupBuy.getReservedQuantity())),
                groupBuy.getStartsAt(), groupBuy.getEndsAt(),
                groupBuy.getStatus(), thumbnailUrl, detailImageUrls,
                groupBuy.getCreatedAt(), groupBuy.getUpdatedAt(), product.getRegularPrice(),
                productDetailAvailable ? product.getSalePrice() : null, productDetailAvailable);
    }

    private static String imageUrl(Long groupBuyId, Long imageId) {
        return "/group-buys/" + groupBuyId + "/images/" + imageId;
    }
}
