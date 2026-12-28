package com.gonggugonggu.order.service;

import com.gonggugonggu.address.domain.MemberAddress;
import com.gonggugonggu.address.repository.MemberAddressRepository;
import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderRequest;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.payment.OrderPaymentSettlement;
import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import com.gonggugonggu.product.repository.ProductImageReference;
import com.gonggugonggu.product.repository.ProductImageRepository;
import com.gonggugonggu.product.repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;
    private final MemberRepository members;
    private final MemberAddressRepository addresses;
    private final ProductImageRepository images;
    private final ProductRepository products;
    private final OrderPaymentSettlement settlement;

    public OrderService(OrderRepository orders, GroupBuyRepository groupBuys, MemberRepository members,
                        MemberAddressRepository addresses, ProductImageRepository images,
                        ProductRepository products,
                        OrderPaymentSettlement settlement) {
        this.products = products;
        this.settlement = settlement;
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.members = members;
        this.addresses = addresses;
        this.images = images;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderResponse create(String email, Long groupBuyId, String key, OrderRequest request) {
        return checkout(email, groupBuyId, null, key, request);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderResponse createDirect(String email, Long productId, String key, OrderRequest request) {
        return checkout(email, null, productId, key, request);
    }

    private OrderResponse checkout(String email, Long groupBuyId, Long productId, String key, OrderRequest request) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{8,100}") || request.quantity() < 1
                || request.pointAmount() < 0 || request.addressId() < 1) {
            throw new IllegalArgumentException("주문 입력 값이 올바르지 않습니다.");
        }
        Long stockProductId = groupBuyId == null ? productId : groupBuys.findProductIdById(groupBuyId)
                .orElseThrow(GroupBuyNotFoundException::new);
        Product product = products.findWithLockById(stockProductId).orElseThrow(ProductNotFoundException::new);
        GroupBuy groupBuy = groupBuyId == null ? null : groupBuys.findWithLockById(groupBuyId)
                .orElseThrow(GroupBuyNotFoundException::new);
        Member member = members.findWithLockByEmail(email)
                .orElseThrow(() -> new IllegalStateException("회원을 찾을 수 없습니다."));
        Order existing = orders.findByMemberEmailAndIdempotencyKey(email, key).orElse(null);
        if (existing != null) {
            if (!existing.getProduct().getId().equals(product.getId())) throw new IllegalStateException("멱등키가 다른 주문에 이미 사용되었습니다.");
            return duplicate(existing, groupBuyId, request);
        }

        Instant now = Instant.now();
        long totalPrice;
        try {
            totalPrice = Math.multiplyExact(groupBuy == null ? Objects.requireNonNullElse(product.getSalePrice(), 0L) : groupBuy.getUnitPrice(), request.quantity().longValue());
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("주문 금액이 올바르지 않습니다.");
        }
        if (request.pointAmount() > totalPrice) {
            throw new IllegalArgumentException("사용 포인트가 주문 금액을 초과합니다.");
        }
        if (groupBuy == null) product.reserve(request.quantity());
        else {
            groupBuy.reserve(request.quantity(), now);
            product.reserveStock(request.quantity());
        }
        MemberAddress address = addresses.findByIdAndMemberEmail(request.addressId(), email)
                .orElseThrow(() -> new IllegalArgumentException("본인 배송지를 선택해 주세요."));
        member.reservePoints(request.pointAmount());
        Long thumbnailId = images.findReferencesByProductIds(List.of(product.getId()))
                .stream().filter(image -> image.kind() == ProductImageKind.THUMBNAIL)
                .findFirst().map(ProductImageReference::id).orElse(null);
        Order order = orders.saveAndFlush(groupBuy == null
                ? Order.direct(member, product, address, key, thumbnailId, request.quantity(), totalPrice, request.pointAmount(), now)
                : Order.create(member, groupBuy, address, key, thumbnailId, request.quantity(), totalPrice, request.pointAmount(), now));
        if (order.getTossAmount() == 0) {
            settlement.settlePoints(order, member);
            orders.flush();
        }
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> listMine(String email, int page, int size) {
        return orders.findByMemberEmail(email, pageRequest(page, size)).map(OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public OrderResponse getMine(String email, Long id) {
        return OrderResponse.from(orders.findByIdAndMemberEmail(id, email)
                .orElseThrow(OrderNotFoundException::new));
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> listOwned(String email, Long groupBuyId, Long orderId,
                                         OrderStatus status, int page, int size) {
        if (groupBuyId != null) groupBuys.findByIdAndProductOwnerEmail(groupBuyId, email)
                .orElseThrow(GroupBuyNotFoundException::new);
        if (orderId != null && orderId < 1) throw new IllegalArgumentException("주문 번호가 올바르지 않습니다.");
        return orders.searchOwned(email, groupBuyId, orderId, status, pageRequest(page, size))
                .map(OrderResponse::from);
    }

    private OrderResponse duplicate(Order existing, Long groupBuyId, OrderRequest request) {
        if (!existing.matches(groupBuyId, request.quantity(), request.pointAmount(), request.addressId())) {
            throw new IllegalStateException("멱등키가 다른 주문에 이미 사용되었습니다.");
        }
        return OrderResponse.from(existing);
    }

    private PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("페이지 조건이 올바르지 않습니다.");
        }
        return PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }
}
