-- 멤버/운영자 체험 시나리오 v1. MySQL 8.4 / Flyway V20 전용.
-- 기본 실행은 ROLLBACK이다. 적용·백업·검증 방법: docs/demo-scenarios.md
-- 실제 PG 호출/결제 키 없이 포인트 결제의 합성 이력을 만든다.
SET NAMES utf8mb4;
SET time_zone = '+00:00';
SET @demo_now = UTC_TIMESTAMP(6);
SET @demo_credit_key = 'demo-credit:2026-12-28:v1';
SET @demo_prefix = 'demo-scenarios-20261228-';

CREATE TEMPORARY TABLE demo_assert (
    description VARCHAR(120) NOT NULL,
    ok BOOLEAN NOT NULL CHECK (ok = 1)
);
CREATE TEMPORARY TABLE demo_products (
    id BIGINT PRIMARY KEY, name VARCHAR(120), regular_price BIGINT,
    sale_price BIGINT, allocation INT, sale_enabled BOOLEAN,
    stock_before INT DEFAULT NULL, reserved_before INT DEFAULT NULL
);
INSERT INTO demo_products (id, name, regular_price, sale_price, allocation, sale_enabled) VALUES
    (1, '데모 무선 충전 패드', 24900, 19900, 80, TRUE),
    (2, '데모 주방 수세미 세트', 12900, 9900, 120, TRUE),
    (3, '데모 텀블러', 19900, 15900, 60, TRUE),
    (4, '데모 접이식 우산', 16900, 12900, 70, TRUE),
    (5, '데모 USB-C 케이블', 11900, 8900, 140, TRUE),
    (6, '데모 미니 가습기', 29900, 22900, 50, TRUE),
    (7, '데모 에코백', 15900, 12900, 90, TRUE),
    (8, '데모 세탁 세제', 15900, 11900, 100, TRUE),
    (9, '데모 유리 밀폐용기', 22900, 17900, 40, FALSE),
    (10, '데모 독서등', 26900, 21900, 0, TRUE);

CREATE TEMPORARY TABLE demo_groups (
    code VARCHAR(24) PRIMARY KEY, product_id BIGINT, title VARCHAR(120),
    price BIGINT, target INT, cap INT, final_paid INT, status VARCHAR(20),
    starts_at DATETIME(6), ends_at DATETIME(6)
);
INSERT INTO demo_groups VALUES
    ('open', 1, '체험 | 충전 패드 함께 구매 · 모집 중', 15900, 10, 30, NULL, 'OPEN',
        @demo_now - INTERVAL 2 DAY, @demo_now + INTERVAL 21 DAY),
    ('goal', 3, '체험 | 텀블러 목표 달성 · 추가 참여 가능', 12900, 3, 12, NULL, 'OPEN',
        @demo_now - INTERVAL 2 DAY, @demo_now + INTERVAL 14 DAY),
    ('full', 5, '체험 | 케이블 모집 한도 도달', 6900, 4, 4, NULL, 'OPEN',
        @demo_now - INTERVAL 2 DAY, @demo_now + INTERVAL 14 DAY),
    ('success', 2, '체험 | 수세미 공구 성공 · 배송과 반품', 7900, 3, 10, 5, 'SUCCEEDED',
        @demo_now - INTERVAL 8 DAY, @demo_now - INTERVAL 3 DAY),
    ('settled', 7, '체험 | 에코백 공구 성공 · 정산 예상', 9900, 2, 10, 3, 'SUCCEEDED',
        @demo_now - INTERVAL 30 DAY, @demo_now - INTERVAL 21 DAY),
    ('failed', 4, '체험 | 우산 목표 미달 · 자동 환불 완료', 9900, 5, 15, 2, 'FAILED',
        @demo_now - INTERVAL 8 DAY, @demo_now - INTERVAL 3 DAY),
    ('scheduled', 6, '체험 | 가습기 다음 주 오픈 예약', 18900, 5, 20, NULL, 'SCHEDULED',
        TIMESTAMP(DATE(@demo_now + INTERVAL 7 DAY)), TIMESTAMP(DATE(@demo_now + INTERVAL 14 DAY))),
    ('draft', 0, '체험 | 새 상품 공구 초안 · 수정 연습', 8900, 5, 20, NULL, 'DRAFT',
        TIMESTAMP(DATE(@demo_now + INTERVAL 8 DAY)), TIMESTAMP(DATE(@demo_now + INTERVAL 15 DAY)));

-- 상태값 대신 케이스를 정해 공통 금액·시각·배송/환불 상태를 아래에서 일관되게 생성한다.
CREATE TEMPORARY TABLE demo_orders (
    code VARCHAR(32) PRIMARY KEY, product_id BIGINT, group_code VARCHAR(24),
    quantity INT, scenario VARCHAR(24), created_days INT, delivered_days INT
);
INSERT INTO demo_orders VALUES
    ('direct-delivered', 1, NULL, 2, 'DELIVERED', 3, 2),
    ('direct-return-requested', 3, NULL, 1, 'RETURN_REQUESTED', 4, 3),
    ('direct-return-rejected', 4, NULL, 2, 'RETURN_REJECTED', 5, 4),
    ('direct-return-refunded', 5, NULL, 3, 'RETURN_REFUNDED', 7, 6),
    ('direct-cancelled', 6, NULL, 1, 'CUSTOMER_CANCELLED', 2, NULL),
    ('direct-settlement-a', 8, NULL, 2, 'DELIVERED', 23, 22),
    ('direct-settlement-b', 9, NULL, 1, 'DELIVERED', 21, 20),
    ('direct-expired', 2, NULL, 2, 'EXPIRED', 2, NULL),
    ('direct-returnable', 6, NULL, 1, 'DELIVERED', 2, 1),
    ('group-open', 1, 'open', 2, 'WAITING', 1, NULL),
    ('group-goal', 3, 'goal', 4, 'WAITING', 1, NULL),
    ('group-full', 5, 'full', 4, 'WAITING', 1, NULL),
    ('group-delivered', 2, 'success', 2, 'DELIVERED', 4, 2),
    ('group-return-requested', 2, 'success', 3, 'RETURN_REQUESTED', 4, 2),
    ('group-settlement', 7, 'settled', 3, 'DELIVERED', 22, 20),
    ('group-failed-refund', 4, 'failed', 2, 'GROUP_FAILED', 4, NULL),
    ('group-cancelled', 1, 'open', 1, 'CUSTOMER_CANCELLED', 1, NULL);

START TRANSACTION;
INSERT INTO demo_assert SELECT 'Flyway V20', MAX(CAST(version AS UNSIGNED)) = 20
    FROM flyway_schema_history WHERE success = 1;
INSERT INTO demo_assert SELECT 'demo identities', COUNT(*) = 2 FROM members
    WHERE (id = 1 AND role = 'OPERATOR') OR (id = 2 AND role = 'MEMBER');
INSERT INTO demo_assert SELECT 'expected demo products', COUNT(*) = 10
    FROM products p JOIN demo_products d ON p.id = d.id AND p.name = d.name
    WHERE p.owner_id = 1 AND p.archived_at IS NULL;

-- 앱과 같은 상품→회원 순서로 잠근다. 기존 주문·기존 공구의 행은 변경하지 않는다.
SELECT p.id AS locked_product_id FROM products p JOIN demo_products d ON d.id = p.id
    ORDER BY p.id FOR UPDATE;
SELECT id AS locked_member_id FROM members WHERE id = 2 FOR UPDATE;
UPDATE demo_products d JOIN products p ON p.id = d.id
    SET d.stock_before = p.stock_quantity, d.reserved_before = p.reserved_quantity;
SET @demo_enabled = NOT EXISTS (SELECT 1 FROM point_transactions WHERE event_key = @demo_credit_key);
SET @demo_balance_before = (SELECT point_balance FROM members WHERE id = 2);
SET @demo_default_exists = EXISTS (SELECT 1 FROM member_addresses WHERE member_id = 2 AND is_default);
INSERT INTO demo_assert SELECT 'no unmarked partial seed', NOT @demo_enabled OR (
    NOT EXISTS (SELECT 1 FROM orders WHERE idempotency_key LIKE CONCAT(@demo_prefix, '%'))
    AND NOT EXISTS (SELECT 1 FROM group_buys g JOIN demo_groups d ON g.title = d.title)
    AND NOT EXISTS (SELECT 1 FROM products WHERE owner_id = 1 AND name = '체험 등록 연습 상품'));
INSERT INTO demo_assert SELECT 'preexisting point ledger', NOT @demo_enabled OR
    @demo_balance_before = COALESCE(SUM(amount), 0) FROM point_transactions WHERE member_id = 2;

-- 기존 재고에 시연 물량을 추가한다. 이미 확보된 수량과 다른 회원의 주문은 보존한다.
UPDATE products p JOIN demo_products d ON p.id = d.id
SET p.regular_price = COALESCE(p.regular_price, d.regular_price),
    p.sale_price = d.sale_price, p.sale_enabled = d.sale_enabled,
    p.stock_quantity = p.stock_quantity + d.allocation,
    p.sale_published_at = COALESCE(p.sale_published_at, @demo_now - INTERVAL 30 DAY),
    p.updated_at = @demo_now
WHERE @demo_enabled;
INSERT INTO products (owner_id, name, description, category, regular_price,
    sale_enabled, stock_quantity, reserved_quantity, created_at, updated_at)
SELECT 1, '체험 등록 연습 상품',
    '운영자 체험용 미공개 상품입니다. 이름·설명·가격·이미지를 수정한 뒤 공동구매를 열어 보세요.',
    '생활용품', 12900, FALSE, 30, 0, @demo_now, @demo_now WHERE @demo_enabled;
SET @demo_draft_product = (SELECT id FROM products WHERE owner_id = 1 AND name = '체험 등록 연습 상품' LIMIT 1);
INSERT INTO group_buys (product_id, title, unit_price, target_quantity, max_quantity,
    paid_quantity, reserved_quantity, final_paid_quantity, starts_at, ends_at, status, created_at, updated_at)
SELECT IF(d.product_id = 0, @demo_draft_product, d.product_id), d.title, d.price, d.target, d.cap,
    0, 0, d.final_paid, d.starts_at, d.ends_at, d.status,
    LEAST(d.starts_at - INTERVAL 1 DAY, @demo_now), @demo_now
FROM demo_groups d WHERE @demo_enabled;

INSERT INTO member_addresses (member_id, recipient_name, phone, postal_code,
    address_line1, address_line2, is_default, created_at, updated_at)
SELECT 2, '체험 회원(집)', '000-0000-0000', '00000',
    '시연용 가상 주소 · 실제 배송 없음', '집 배송지 예시', NOT @demo_default_exists, @demo_now, @demo_now
WHERE @demo_enabled;
SET @demo_address = IF(@demo_enabled, LAST_INSERT_ID(), NULL);
INSERT INTO member_addresses (member_id, recipient_name, phone, postal_code,
    address_line1, address_line2, is_default, created_at, updated_at)
SELECT 2, '체험 회원(회사)', '000-0000-0000', '00000',
    '시연용 가상 주소 · 실제 배송 없음', '회사 배송지 예시', FALSE, @demo_now, @demo_now
WHERE @demo_enabled;

INSERT INTO orders (member_id, group_buy_id, product_id, order_type, idempotency_key,
    toss_order_id, address_id, product_name, thumbnail_image_id, unit_price, quantity,
    total_price, point_amount, toss_amount, status, payment_status, payment_expires_at,
    recipient_name, phone, postal_code, address_line1, address_line2,
    shipment_status, delivered_at, return_status, return_reason, return_rejection_reason,
    return_requested_at, cancellation_reason, cancellation_requested_at, cancellation_completed_at,
    refund_policy_id, refund_point_amount, refund_toss_amount, created_at, updated_at)
SELECT 2, g.id, d.product_id, IF(d.group_code IS NULL, 'DIRECT', 'GROUP_BUY'),
    CONCAT(@demo_prefix, d.code), CONCAT(@demo_prefix, d.code), @demo_address, p.name,
    (SELECT MIN(i.id) FROM product_images i WHERE i.product_id = p.id AND i.kind = 'THUMBNAIL'),
    COALESCE(g.unit_price, p.sale_price), d.quantity,
    COALESCE(g.unit_price, p.sale_price) * d.quantity,
    IF(d.scenario = 'EXPIRED', 0, COALESCE(g.unit_price, p.sale_price) * d.quantity),
    IF(d.scenario = 'EXPIRED', COALESCE(g.unit_price, p.sale_price) * d.quantity, 0),
    CASE WHEN d.scenario = 'EXPIRED' THEN 'EXPIRED'
        WHEN d.scenario IN ('CUSTOMER_CANCELLED', 'GROUP_FAILED', 'RETURN_REFUNDED') THEN 'CANCELLED'
        ELSE 'PAID' END,
    CASE WHEN d.scenario = 'EXPIRED' THEN 'EXPIRED'
        WHEN d.scenario IN ('CUSTOMER_CANCELLED', 'GROUP_FAILED', 'RETURN_REFUNDED') THEN 'CANCELLED'
        ELSE 'PAID' END,
    @demo_now - INTERVAL d.created_days DAY + INTERVAL 10 MINUTE,
    '체험 회원(집)', '000-0000-0000', '00000', '시연용 가상 주소 · 실제 배송 없음', '합성 주문 이력',
    CASE WHEN d.scenario = 'RETURN_REFUNDED' THEN 'RETURNED'
        WHEN d.delivered_days IS NOT NULL THEN 'DELIVERED'
        WHEN d.scenario = 'CUSTOMER_CANCELLED' AND d.group_code IS NULL THEN 'CANCELLED'
        ELSE NULL END,
    IF(d.delivered_days IS NULL, NULL, @demo_now - INTERVAL d.delivered_days DAY),
    CASE d.scenario WHEN 'RETURN_REQUESTED' THEN 'REQUESTED' WHEN 'RETURN_REJECTED' THEN 'REJECTED'
        WHEN 'RETURN_REFUNDED' THEN 'REFUNDED' ELSE NULL END,
    IF(d.scenario LIKE 'RETURN_%', '체험용 반품 신청: 구성품을 확인하고 반품 심사를 연습해 보세요.', NULL),
    IF(d.scenario = 'RETURN_REJECTED', '체험용 반려 예시: 신청한 사유를 확인한 결과 반품 조건에 해당하지 않습니다.', NULL),
    IF(d.scenario LIKE 'RETURN_%', @demo_now - INTERVAL d.delivered_days DAY + INTERVAL 1 HOUR, NULL),
    CASE d.scenario WHEN 'CUSTOMER_CANCELLED' THEN 'CUSTOMER_REQUEST' WHEN 'GROUP_FAILED' THEN 'GROUP_BUY_FAILED'
        WHEN 'RETURN_REFUNDED' THEN 'RETURN_APPROVED' ELSE NULL END,
    CASE WHEN d.scenario = 'CUSTOMER_CANCELLED' THEN @demo_now - INTERVAL d.created_days DAY + INTERVAL 5 MINUTE
        WHEN d.scenario = 'GROUP_FAILED' THEN g.ends_at + INTERVAL 1 MINUTE
        WHEN d.scenario = 'RETURN_REFUNDED' THEN @demo_now - INTERVAL d.delivered_days DAY + INTERVAL 2 HOUR
        ELSE NULL END,
    CASE WHEN d.scenario = 'CUSTOMER_CANCELLED' THEN @demo_now - INTERVAL d.created_days DAY + INTERVAL 5 MINUTE
        WHEN d.scenario = 'GROUP_FAILED' THEN g.ends_at + INTERVAL 1 MINUTE
        WHEN d.scenario = 'RETURN_REFUNDED' THEN @demo_now - INTERVAL d.delivered_days DAY + INTERVAL 2 HOUR
        ELSE NULL END,
    IF(d.scenario IN ('CUSTOMER_CANCELLED', 'GROUP_FAILED', 'RETURN_REFUNDED'), 'FULL_REFUND_V1', NULL),
    IF(d.scenario IN ('CUSTOMER_CANCELLED', 'GROUP_FAILED', 'RETURN_REFUNDED'), COALESCE(g.unit_price, p.sale_price) * d.quantity, NULL),
    IF(d.scenario IN ('CUSTOMER_CANCELLED', 'GROUP_FAILED', 'RETURN_REFUNDED'), 0, NULL),
    @demo_now - INTERVAL d.created_days DAY, @demo_now
FROM demo_orders d JOIN products p ON p.id = d.product_id
LEFT JOIN demo_groups dg ON dg.code = d.group_code
LEFT JOIN group_buys g ON g.title = dg.title AND g.product_id = d.product_id
WHERE @demo_enabled;

UPDATE products p JOIN (
    SELECT o.product_id, SUM(o.quantity) AS sold FROM orders o
    WHERE o.member_id = 2 AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND o.status = 'PAID'
    GROUP BY o.product_id
) s ON s.product_id = p.id
SET p.stock_quantity = p.stock_quantity - s.sold, p.updated_at = @demo_now WHERE @demo_enabled;
UPDATE group_buys g JOIN demo_groups d ON g.title = d.title
SET g.paid_quantity = (SELECT COALESCE(SUM(o.quantity), 0) FROM orders o WHERE o.group_buy_id = g.id AND o.status = 'PAID'),
    g.updated_at = @demo_now WHERE @demo_enabled;

INSERT INTO point_transactions (member_id, event_key, type, amount, created_at, updated_at)
SELECT 2, @demo_credit_key, 'DEMO_CREDIT', 1000000, @demo_now - INTERVAL 40 DAY, @demo_now WHERE @demo_enabled;
INSERT INTO point_transactions (member_id, event_key, type, amount, created_at, updated_at)
SELECT 2, CONCAT('order-spend:', o.id), 'ORDER_SPEND', -o.point_amount, o.created_at, @demo_now
FROM orders o WHERE @demo_enabled AND o.member_id = 2
    AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND o.point_amount > 0;
INSERT INTO point_transactions (member_id, event_key, type, amount, created_at, updated_at)
SELECT 2, CONCAT('order-refund:', o.id), 'ORDER_REFUND', o.refund_point_amount, o.cancellation_completed_at, @demo_now
FROM orders o WHERE @demo_enabled AND o.member_id = 2
    AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND o.refund_point_amount > 0;
SET @demo_net_spend = (SELECT COALESCE(SUM(point_amount), 0) FROM orders
    WHERE member_id = 2 AND idempotency_key LIKE CONCAT(@demo_prefix, '%') AND status = 'PAID');
UPDATE members SET point_balance = point_balance + 1000000 - @demo_net_spend, updated_at = @demo_now
    WHERE id = 2 AND @demo_enabled;

INSERT INTO operator_notifications (recipient_id, event_key, type, group_buy_id, product_id,
    order_id, quantity, read_at, created_at, updated_at)
SELECT 1, CONCAT('ORDER_PAID-', o.id), 'ORDER_PAID', o.group_buy_id, o.product_id, o.id, o.quantity,
    IF(o.created_at < @demo_now - INTERVAL 3 DAY, o.created_at + INTERVAL 1 HOUR, NULL), o.created_at, @demo_now
FROM orders o WHERE @demo_enabled AND o.member_id = 2
    AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND o.point_amount > 0;
INSERT INTO operator_notifications (recipient_id, event_key, type, group_buy_id, product_id,
    paid_quantity, target_quantity, read_at, created_at, updated_at)
SELECT 1, CONCAT('TARGET_REACHED-', g.id), 'TARGET_REACHED', g.id, g.product_id,
    COALESCE(g.final_paid_quantity, g.paid_quantity), g.target_quantity,
    IF(g.status = 'SUCCEEDED', g.ends_at, NULL),
    (SELECT MAX(o.created_at) FROM orders o WHERE o.group_buy_id = g.id), @demo_now
FROM group_buys g JOIN demo_groups d ON d.title = g.title
WHERE @demo_enabled AND COALESCE(g.final_paid_quantity, g.paid_quantity) >= g.target_quantity;

INSERT INTO demo_assert SELECT '17 new orders', NOT @demo_enabled OR COUNT(*) = 17 FROM orders
    WHERE member_id = 2 AND idempotency_key LIKE CONCAT(@demo_prefix, '%');
INSERT INTO demo_assert SELECT '8 new groups', NOT @demo_enabled OR COUNT(*) = 8
    FROM group_buys g JOIN demo_groups d ON g.title = d.title;
INSERT INTO demo_assert SELECT 'point ledger balance', NOT @demo_enabled OR
    (SELECT point_balance FROM members WHERE id = 2) = SUM(amount) FROM point_transactions WHERE member_id = 2;
INSERT INTO demo_assert SELECT 'nonnegative available points', NOT @demo_enabled OR point_balance >= reserved_points
    FROM members WHERE id = 2;
INSERT INTO demo_assert SELECT 'order amounts and PG isolation', NOT @demo_enabled OR COUNT(*) = 0 FROM orders
    WHERE member_id = 2 AND idempotency_key LIKE CONCAT(@demo_prefix, '%') AND (
        total_price <> unit_price * quantity OR total_price <> point_amount + toss_amount
        OR payment_key IS NOT NULL OR next_recovery_attempt_at IS NOT NULL
        OR (status <> 'EXPIRED' AND toss_amount <> 0));
INSERT INTO demo_assert SELECT 'group capacity and final snapshot', NOT @demo_enabled OR COUNT(*) = 0
    FROM group_buys g JOIN demo_groups d ON g.title = d.title WHERE
        g.paid_quantity + g.reserved_quantity > g.max_quantity
        OR (g.status = 'SUCCEEDED' AND g.final_paid_quantity < g.target_quantity)
        OR (g.status = 'FAILED' AND (g.final_paid_quantity >= g.target_quantity OR g.paid_quantity <> 0));
INSERT INTO demo_assert SELECT 'stock bounds', NOT @demo_enabled OR COUNT(*) = 0
    FROM products p JOIN demo_products d ON d.id = p.id
    WHERE p.stock_quantity < p.reserved_quantity OR p.reserved_quantity < 0;
INSERT INTO demo_assert SELECT 'exact stock delta and preserved reservations', NOT @demo_enabled OR COUNT(*) = 0
    FROM products p JOIN demo_products d ON d.id = p.id WHERE
        p.reserved_quantity <> d.reserved_before OR p.stock_quantity <> d.stock_before + d.allocation - (
            SELECT COALESCE(SUM(o.quantity), 0) FROM orders o WHERE o.product_id = p.id AND o.member_id = 2
                AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND o.status = 'PAID');
INSERT INTO demo_assert SELECT 'exact paid group counts', NOT @demo_enabled OR COUNT(*) = 0
    FROM group_buys g JOIN demo_groups d ON d.title = g.title WHERE g.paid_quantity <> (
        SELECT COALESCE(SUM(o.quantity), 0) FROM orders o WHERE o.group_buy_id = g.id AND o.status = 'PAID');
INSERT INTO demo_assert SELECT 'one spend per paid history and matching refund', NOT @demo_enabled OR COUNT(*) = 0
    FROM orders o LEFT JOIN point_transactions s ON s.event_key = CONCAT('order-spend:', o.id)
    LEFT JOIN point_transactions r ON r.event_key = CONCAT('order-refund:', o.id)
    WHERE o.member_id = 2 AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND (
        (o.point_amount > 0 AND (s.id IS NULL OR s.amount <> -o.point_amount))
        OR (o.status = 'EXPIRED' AND s.id IS NOT NULL)
        OR (o.status = 'CANCELLED' AND (r.id IS NULL OR r.amount <> o.point_amount))
        OR (o.status <> 'CANCELLED' AND r.id IS NOT NULL));
INSERT INTO demo_assert SELECT 'order chronology', NOT @demo_enabled OR COUNT(*) = 0
    FROM orders o LEFT JOIN group_buys g ON g.id = o.group_buy_id
    WHERE o.member_id = 2 AND o.idempotency_key LIKE CONCAT(@demo_prefix, '%') AND (
        o.payment_expires_at <> o.created_at + INTERVAL 10 MINUTE
        OR o.delivered_at < o.created_at OR o.return_requested_at < o.delivered_at
        OR o.cancellation_completed_at < o.cancellation_requested_at
        OR (g.id IS NOT NULL AND (o.created_at < g.starts_at OR o.created_at >= g.ends_at))
        OR (o.delivered_at IS NOT NULL AND g.id IS NOT NULL AND o.delivered_at < g.ends_at));
INSERT INTO demo_assert SELECT '20 synthetic notifications', NOT @demo_enabled OR COUNT(*) = 20
    FROM operator_notifications n WHERE n.order_id IN (
        SELECT id FROM orders WHERE member_id = 2 AND idempotency_key LIKE CONCAT(@demo_prefix, '%'))
        OR (n.type = 'TARGET_REACHED' AND n.group_buy_id IN (
            SELECT g.id FROM group_buys g JOIN demo_groups d ON d.title = g.title));
INSERT INTO demo_assert SELECT 'one default address', NOT @demo_enabled OR COUNT(*) = 1
    FROM member_addresses WHERE member_id = 2 AND is_default;

SELECT IF(@demo_enabled, 'seed prepared', 'already seeded: no changes') AS result;
SELECT description, ok FROM demo_assert;
SELECT order_type, status, shipment_status, return_status, COUNT(*) AS order_count
    FROM orders WHERE member_id = 2 AND idempotency_key LIKE CONCAT(@demo_prefix, '%')
    GROUP BY order_type, status, shipment_status, return_status;
SELECT point_balance, reserved_points FROM members WHERE id = 2;
ROLLBACK; -- DEMO_TRANSACTION_END
