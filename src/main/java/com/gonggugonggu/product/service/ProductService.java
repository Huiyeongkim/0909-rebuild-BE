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
import com.gonggugonggu.product.exception.ProductImageNotFoundException;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import com.gonggugonggu.product.exception.ThumbnailAlreadyExistsException;
import com.gonggugonggu.product.repository.ProductImageReference;
import com.gonggugonggu.product.repository.ProductImageRepository;
import com.gonggugonggu.product.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
                owner, request.name(), request.description(), request.category()));
        return ProductResponse.from(product, List.of());
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(String email) {
        List<Product> owned = products.findAllByOwnerEmailOrderByCreatedAtDescIdDesc(email);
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
        ensureMutable(product);
        product.update(request.name(), request.description(), request.category());
        products.flush();
        return response(product);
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
        images.delete(image);
    }

    private Product owned(String email, Long productId) {
        return products.findByIdAndOwnerEmail(productId, email)
                .orElseThrow(ProductNotFoundException::new);
    }

    private Product ownedWithLock(String email, Long productId) {
        return products.findWithLockByIdAndOwnerEmail(productId, email)
                .orElseThrow(ProductNotFoundException::new);
    }

    private ProductResponse response(Product product) {
        return ProductResponse.from(product, images.findReferencesByProductIds(List.of(product.getId())));
    }

    private void ensureMutable(Product product) {
        if (groupBuys.existsByProductIdAndStatusNot(product.getId(), GroupBuyStatus.DRAFT)) {
            throw new IllegalStateException("공개된 공동구매의 상품은 수정할 수 없습니다.");
        }
    }
}
