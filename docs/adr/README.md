# 아키텍처 결정 기록(ADR)

ADR은 이 서비스의 중요한 설계 선택과 그 이유를 코드와 함께 보관한다. API·도메인 명세는 동작을 설명하고, ADR은 왜 그 방식을 택했는지와 그 결과를 설명한다. 한 파일에는 한 가지 결정만 기록한다. [ADR의 기본 취지](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions)를 따른다.

## 작성 규칙

1. 파일명은 `0001-YYYY-MM-DD-short-topic.md`처럼 네 자리 번호·작성일·짧은 영문 주제로 만든다. 제목은 `ADR-0001: 결정 제목`으로 쓰고 번호를 파일명과 맞춘다. 번호와 파일명은 재사용하거나 바꾸지 않는다. 파일명의 날짜와 본문의 `작성일`은 이 ADR을 처음 기록한 날이며, 합의된 날은 별도 `결정일`에 적는다.
2. [TEMPLATE.md](TEMPLATE.md)를 복사해 제목, 메타데이터, 아래의 고정된 절을 채운다. 결정·근거·결과를 구분해 쓴다.
3. 상태는 `PROPOSED`(검토 중), `ACCEPTED`(합의됨), `SUPERSEDED`(다른 ADR로 대체됨) 중 하나로 쓴다. 아직 정하지 않은 사항을 채택된 결정처럼 기록하지 않는다.
4. 실제로 검토한 대안과 근거만 적는다. 모르는 날짜·근거는 추정하지 않고 `미정`으로 표시한다.
5. 관련 API·도메인 명세를 상대 링크로 연결하고, 구현 파일이 생기면 해당 파일도 연결한다. 같은 주제의 결정이 바뀌면 새 번호·작성일의 ADR을 만들고 옛 ADR은 `SUPERSEDED`로 바꿔 두 문서의 대체 관계를 연결한다. 단순 오탈자 수정에는 새 ADR을 만들지 않는다.
6. 새 ADR을 만들거나 상태를 바꾸면 아래 목록도 갱신한다. 구현 전에 관련 ADR의 현재 상태를 확인한다.

## 결정 목록

| 번호 | 작성일 | 상태 | 결정 |
| --- | --- | --- | --- |
| [ADR-0001](0001-2026-12-24-flyway-schema-migrations.md) | 2026-12-24 | ACCEPTED | Flyway로 MySQL 스키마 변경 관리 |
| [ADR-0002](0002-2026-12-24-server-session-authentication.md) | 2026-12-24 | ACCEPTED | 서버 세션과 쿠키로 로그인 상태 관리 |
| [ADR-0003](0003-2026-12-24-db-product-images.md) | 2026-12-24 | ACCEPTED | 상품 이미지를 MySQL에 저장 |
| [ADR-0004](0004-2026-12-24-published-product-freeze.md) | 2026-12-24 | SUPERSEDED | 공동구매 공개 후 상품 정보 고정 |
| [ADR-0005](0005-2026-12-24-toss-test-payment-confirmation.md) | 2026-12-24 | ACCEPTED | Toss 테스트 결제를 서버에서 확인하고 복구 |
| [ADR-0006](0006-2026-12-24-order-cancellation-recovery.md) | 2026-12-24 | SUPERSEDED | 주문 취소 접수와 결제 복원을 분리해 복구 |
| [ADR-0007](0007-2026-12-24-group-buy-close-settlement.md) | 2026-12-24 | ACCEPTED | 결제 대기 주문 정리 후 공동구매 성립 판정 |
| [ADR-0008](0008-2026-12-24-virtual-shipping-reward.md) | 2026-12-24 | SUPERSEDED | 가상 배송 상태 저장과 Toss 결제액 기준 구매 적립 |
| [ADR-0009](0009-2026-12-24-operator-reapplication-history.md) | 2026-12-24 | ACCEPTED | 운영자 신청 반려 후 새 신청을 이력으로 보존 |
| [ADR-0010](0010-2026-12-24-order-return-refund.md) | 2026-12-24 | SUPERSEDED | 가상 배송 주문의 반품 심사와 전액 환불 |
| [ADR-0011](0011-2026-12-24-indefinite-points.md) | 2026-12-24 | ACCEPTED | 첫 버전 포인트를 유효기간 없이 유지 |
| [ADR-0012](0012-2026-12-24-single-ec2-docker-deployment.md) | 2026-12-24 | SUPERSEDED | 단일 EC2에서 Docker Compose로 백엔드 배포 |
| [ADR-0013](0013-2026-12-24-order-recovery-scheduling.md) | 2026-12-24 | ACCEPTED | 결제 만료·취소 복구 시도 간격과 미해결 건 조회 |
| [ADR-0014](0014-2026-12-24-cancellation-record-settlement-candidates.md) | 2026-12-24 | ACCEPTED | 취소 기록과 정산 대상 후보를 주문 상태에서 조회 |
| [ADR-0015](0015-2026-12-25-settlement-preview-policy.md) | 2026-12-25 | ACCEPTED | 시연용 5% 수수료·플랫폼 부담 포인트와 환불 제외 내역 |
| [ADR-0016](0016-2026-12-25-split-ec2-ghcr-deployment.md) | 2026-12-25 | ACCEPTED | DB·앱 EC2 분리와 GHCR 이미지 배포 |
| [ADR-0017](0017-2026-12-27-product-archive.md) | 2026-12-27 | SUPERSEDED | 공동구매 이력이 있는 상품은 보관 |
| [ADR-0018](0018-2026-12-27-group-buy-scheduling.md) | 2026-12-27 | SUPERSEDED | 예약 공동구매를 시작 시각에 자동 공개 |
| [ADR-0019](0019-2026-12-28-shared-purchase-orders.md) | 2026-12-28 | SUPERSEDED | 일반 구매와 공동구매의 주문 처리 공유 |
| [ADR-0020](0020-2026-12-28-direct-sale-product-history.md) | 2026-12-28 | ACCEPTED | 일반 판매 공개 후 상품 고정과 이력 보관 |
| [ADR-0021](0021-2026-12-28-shared-product-inventory.md) | 2026-12-28 | ACCEPTED | 일반 구매와 공동구매의 공통 상품 재고 |
| [ADR-0022](0022-2026-12-28-public-scheduled-group-buys.md) | 2026-12-28 | ACCEPTED | 예약 공동구매를 시작 전 상태로 공개 |
