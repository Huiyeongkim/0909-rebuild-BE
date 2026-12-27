package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.dto.GroupBuyRequest;
import com.gonggugonggu.groupbuy.dto.GroupBuyResponse;
import com.gonggugonggu.groupbuy.dto.GroupBuyUpdateRequest;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImage;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.dto.ProductImageData;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import com.gonggugonggu.product.repository.ProductImageReference;
import com.gonggugonggu.product.repository.ProductImageRepository;
import com.gonggugonggu.product.repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class GroupBuyService {
    private final GroupBuyRepository groupBuys;
    private final ProductRepository products;
    private final ProductImageRepository images;

    public GroupBuyService(GroupBuyRepository groupBuys, ProductRepository products,
                           ProductImageRepository images) {
        this.groupBuys = groupBuys;
        this.products = products;
        this.images = images;
    }

    @Transactional
    public GroupBuyResponse create(String email, GroupBuyRequest request) {
        Product product = products.findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(request.productId(), email)
                .orElseThrow(ProductNotFoundException::new);
        GroupBuy groupBuy = groupBuys.saveAndFlush(GroupBuy.draft(product, request.title(),
                request.unitPrice(), request.targetQuantity(), request.maxQuantity(),
                request.startsAt(), request.endsAt()));
        return response(groupBuy);
    }

    @Transactional(readOnly = true)
    public List<GroupBuyResponse> listOwned(String email) {
        return responses(groupBuys.findAllByProductOwnerEmailOrderByCreatedAtDescIdDesc(email));
    }

    @Transactional(readOnly = true)
    public GroupBuyResponse getOwned(String email, Long id) {
        return response(owned(email, id));
    }

    @Transactional
    public GroupBuyResponse update(String email, Long id, GroupBuyUpdateRequest request) {
        GroupBuy groupBuy = groupBuys.findOwnedWithLock(id, email)
                .orElseThrow(GroupBuyNotFoundException::new);
        Instant now = Instant.now();
        if (groupBuy.getStatus() == GroupBuyStatus.SCHEDULED && !now.isBefore(groupBuy.getStartsAt())) {
            throw new IllegalStateException("모집 시작 시각이 지난 예약은 수정할 수 없습니다.");
        }
        if (groupBuy.getStatus() == GroupBuyStatus.SCHEDULED && request.startsAt() != null
                && !now.isBefore(request.startsAt())) {
            throw new IllegalArgumentException("예약 시작 시각은 미래여야 합니다.");
        }
        groupBuy.update(request.title(), request.unitPrice(), request.targetQuantity(),
                request.maxQuantity(), request.startsAt(), request.endsAt());
        groupBuys.flush();
        return response(groupBuy);
    }

    @Transactional
    public GroupBuyResponse schedule(String email, Long id) {
        GroupBuy candidate = owned(email, id);
        Product product = products.findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(
                candidate.getProduct().getId(), email).orElseThrow(ProductNotFoundException::new);
        GroupBuy groupBuy = groupBuys.findOwnedWithLock(id, email)
                .orElseThrow(GroupBuyNotFoundException::new);
        groupBuy.schedule(Instant.now(), images.existsByProductIdAndKind(product.getId(), ProductImageKind.THUMBNAIL));
        groupBuys.flush();
        return response(groupBuy);
    }

    @Transactional
    public void openScheduled(Long id, Instant now) {
        GroupBuy candidate = groupBuys.findById(id).orElse(null);
        if (candidate == null || candidate.getStatus() != GroupBuyStatus.SCHEDULED) return;
        Product product = products.findById(candidate.getProduct().getId()).orElse(null);
        if (product == null) return;
        Product lockedProduct = products.findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(
                product.getId(), product.getOwner().getEmail()).orElse(null);
        if (lockedProduct == null) return;
        GroupBuy groupBuy = groupBuys.findWithLockById(id).orElse(null);
        if (groupBuy == null || groupBuy.getStatus() != GroupBuyStatus.SCHEDULED
                || now.isBefore(groupBuy.getStartsAt())) return;
        if (!now.isBefore(groupBuy.getEndsAt())) {
            groupBuy.resetMissedSchedule(now);
            return;
        }
        groupBuy.open(now, images.existsByProductIdAndKind(lockedProduct.getId(), ProductImageKind.THUMBNAIL));
    }

    @Transactional
    public void delete(String email, Long id) {
        GroupBuy groupBuy = groupBuys.findOwnedWithLock(id, email)
                .orElseThrow(GroupBuyNotFoundException::new);
        groupBuy.deleteBeforeOpening();
        groupBuys.delete(groupBuy);
    }

    @Transactional
    public GroupBuyResponse open(String email, Long id) {
        GroupBuy candidate = owned(email, id);
        Product product = products.findWithLockByIdAndOwnerEmailAndArchivedAtIsNull(candidate.getProduct().getId(), email)
                .orElseThrow(ProductNotFoundException::new);
        GroupBuy groupBuy = groupBuys.findOwnedWithLock(id, email)
                .orElseThrow(GroupBuyNotFoundException::new);
        if (groupBuy.getStatus() != GroupBuyStatus.DRAFT) {
            throw new IllegalStateException("초안 공동구매만 즉시 공개할 수 있습니다.");
        }
        groupBuy.open(Instant.now(), images.existsByProductIdAndKind(product.getId(), ProductImageKind.THUMBNAIL));
        groupBuys.flush();
        return response(groupBuy);
    }

    @Transactional(readOnly = true)
    public Page<GroupBuyResponse> search(String q, GroupBuyStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 50 || status == GroupBuyStatus.DRAFT
                || status == GroupBuyStatus.SCHEDULED
                || (q != null && q.trim().length() > 120)) {
            throw new IllegalArgumentException("검색 조건이 올바르지 않습니다.");
        }
        String keyword = q == null || q.isBlank() ? null : q.trim();
        Page<GroupBuy> result = groupBuys.searchPublished(GroupBuyStatus.DRAFT, GroupBuyStatus.SCHEDULED,
                status, keyword,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        Map<Long, List<ProductImageReference>> references = references(result.getContent());
        return result.map(groupBuy -> GroupBuyResponse.from(groupBuy,
                references.getOrDefault(groupBuy.getProduct().getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public GroupBuyResponse getPublished(Long id) {
        GroupBuy groupBuy = groupBuys.findPublishedById(id, GroupBuyStatus.DRAFT, GroupBuyStatus.SCHEDULED)
                .orElseThrow(GroupBuyNotFoundException::new);
        return response(groupBuy);
    }

    @Transactional(readOnly = true)
    public ProductImageData publicImage(Long id, Long imageId) {
        GroupBuy groupBuy = groupBuys.findPublishedById(id, GroupBuyStatus.DRAFT, GroupBuyStatus.SCHEDULED)
                .orElseThrow(GroupBuyNotFoundException::new);
        ProductImage image = images.findByIdAndProductId(imageId, groupBuy.getProduct().getId())
                .orElseThrow(GroupBuyNotFoundException::new);
        return new ProductImageData(image.getMimeType(), image.content());
    }

    private GroupBuy owned(String email, Long id) {
        return groupBuys.findByIdAndProductOwnerEmail(id, email)
                .orElseThrow(GroupBuyNotFoundException::new);
    }

    private GroupBuyResponse response(GroupBuy groupBuy) {
        return GroupBuyResponse.from(groupBuy,
                images.findReferencesByProductIds(List.of(groupBuy.getProduct().getId())));
    }

    private List<GroupBuyResponse> responses(List<GroupBuy> buys) {
        Map<Long, List<ProductImageReference>> references = references(buys);
        return buys.stream().map(groupBuy -> GroupBuyResponse.from(groupBuy,
                references.getOrDefault(groupBuy.getProduct().getId(), List.of()))).toList();
    }

    private Map<Long, List<ProductImageReference>> references(List<GroupBuy> buys) {
        if (buys.isEmpty()) return Map.of();
        List<Long> ids = buys.stream().map(groupBuy -> groupBuy.getProduct().getId()).distinct().toList();
        return images.findReferencesByProductIds(ids).stream()
                .collect(Collectors.groupingBy(ProductImageReference::productId));
    }
}
