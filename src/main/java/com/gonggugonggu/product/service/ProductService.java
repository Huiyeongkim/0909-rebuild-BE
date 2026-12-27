package com.gonggugonggu.product.service;

import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImage;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.dto.ProductImageData;
import com.gonggugonggu.product.dto.ProductImageResponse;
import com.gonggugonggu.product.dto.ProductRequest;
import com.gonggugonggu.product.dto.ProductResponse;
import com.gonggugonggu.product.dto.ProductUpdateRequest;
import com.gonggugonggu.product.exception.ProductChangeConflictException;
import com.gonggugonggu.product.exception.ProductImageNotFoundException;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import com.gonggugonggu.product.exception.ThumbnailAlreadyExistsException;
import com.gonggugonggu.product.repository.ProductImageReference;
import com.gonggugonggu.product.repository.ProductImageRepository;
import com.gonggugonggu.product.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductService {
    private final ProductRepository products;
    private final ProductImageRepository images;
    private final MemberRepository members;
    private final GroupBuyRepository groupBuys;

    public ProductService(ProductRepository products, ProductImageRepository images, MemberRepository members,
                          GroupBuyRepository groupBuys) {
        this.products = products;
        this.images = images;
        this.members = members;
        this.groupBuys = groupBuys;
    }

    @Transactional
    public ProductResponse create(String email, ProductRequest request) {
        Member owner = members.findByEmail(email).orElseThrow(ProductNotFoundException::new);
        Product product = products.saveAndFlush(Product.create(
                owner, request.name(), request.description(), request.category(), request.regularPrice()));
        return ProductResponse.from(product, List.of());
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(String email) {
        List<Product> owned = products.findAllByOwnerEmailAndArchivedAtIsNullOrderByCreatedAtDescIdDesc(email);
        if (owned.isEmpty()) {
            return List.of();
        }
        List<Long> ids = owned.stream().map(Product::getId).toList();
        Map<Long, List<ProductImageReference>> references = images.findReferencesByProductIds(ids).stream()
                .collect(Collectors.groupingBy(ProductImageReference::productId));
        return owned.stream().map(product -> ProductResponse.from(
                product, references.getOrDefault(product.getId(), List.of()))).toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse get(String email, Long productId) {
        Product product = owned(email, productId);
        return response(product);
    }

    @Transactional
    public ProductResponse update(String email, Long productId, ProductUpdateRequest request) {
        Product product = ownedWithLock(email, productId);
        boolean published = hasPublishedGroupBuy(product);
        if (published && (product.getRegularPrice() != null || request.name() != null
                || request.description() != null || request.category() != null || request.regularPrice() == null)) {
            throw new IllegalStateException("공개된 공동구매의 상품은 수정할 수 없습니다.");
        }
        product.update(request.name(), request.description(), request.category(), request.regularPrice());
        products.flush();
        return response(product);
    }

    @Transactional
    public void delete(String email, Long productId) {
        Product product = ownedWithLock(email, productId);
        var linked = groupBuys.findAllByProductId(productId);
        if (linked.stream().anyMatch(buy -> buy.getStatus() == GroupBuyStatus.DRAFT
                || buy.getStatus() == GroupBuyStatus.SCHEDULED
                || buy.getStatus() == GroupBuyStatus.OPEN
                || buy.getStatus() == GroupBuyStatus.CLOSING)) {
            throw new ProductChangeConflictException("연결된 초안·예약·진행 중 공동구매를 먼저 정리해 주세요.");
        }
        if (!linked.isEmpty()) {
            product.archive(Instant.now());
            return;
        }
        images.deleteAllByProductId(productId);
        images.flush();
        products.delete(product);
    }

    @Transactional
    public ProductImageResponse upload(String email, Long productId, ProductImageKind kind, byte[] content) {
        Product product = ownedWithLock(email, productId);
        ensureMutable(product);
        if (kind == ProductImageKind.THUMBNAIL
                && images.existsByProductIdAndKind(productId, ProductImageKind.THUMBNAIL)) {
            throw new ThumbnailAlreadyExistsException();
        }
        ProductImage image = images.saveAndFlush(ProductImage.upload(product, kind, content));
        return ProductImageResponse.from(image);
    }

    @Transactional(readOnly = true)
    public ProductImageData image(String email, Long productId, Long imageId) {
        owned(email, productId);
        ProductImage image = images.findByIdAndProductId(imageId, productId)
                .orElseThrow(ProductImageNotFoundException::new);
        return new ProductImageData(image.getMimeType(), image.content());
    }

    @Transactional
    public void deleteImage(String email, Long productId, Long imageId) {
        Product product = ownedWithLock(email, productId);
        ensureMutable(product);
        ProductImage image = images.findByIdAndProductId(imageId, productId)
                .orElseThrow(ProductImageNotFoundException::new);
        if (image.getKind() == ProductImageKind.THUMBNAIL
                && groupBuys.existsByProductIdAndStatus(productId, GroupBuyStatus.SCHEDULED)) {
            throw new ProductChangeConflictException("예약된 공동구매가 있어 대표 이미지를 삭제할 수 없습니다.");
        }
        images.delete(image);
    }

    private Product owned(String email, Long productId) {
        return products.findByIdAndOwnerEmailAndArchivedAtIsNull(productId, email)
                .orElseThrow(ProductNotFoundException::new);
    }

    private Product ownedWithLock(String email, Long productId) {
        return products.findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(productId, email)
                .orElseThrow(ProductNotFoundException::new);
    }

    private ProductResponse response(Product product) {
        return ProductResponse.from(product, images.findReferencesByProductIds(List.of(product.getId())));
    }

    private void ensureMutable(Product product) {
        if (hasPublishedGroupBuy(product)) {
            throw new IllegalStateException("공개된 공동구매의 상품은 수정할 수 없습니다.");
        }
    }

    private boolean hasPublishedGroupBuy(Product product) {
        return groupBuys.existsByProductIdAndStatusIn(product.getId(), List.of(
                GroupBuyStatus.OPEN, GroupBuyStatus.CLOSING,
                GroupBuyStatus.SUCCEEDED, GroupBuyStatus.FAILED));
    }
}
