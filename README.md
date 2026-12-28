# 공구공구 백엔드

Java 21, Spring Boot, MySQL로 만든 공동구매 서비스 API다.

[사이트 열기](https://090909090909.vercel.app/)

## 주요 기능

- **회원:** 가입·세션 로그인, 배송지·포인트 관리, 운영자 자격 신청, 공동구매 주문과 포인트·Toss 테스트 결제, 주문 취소·반품
- **운영자:** 상품·이미지·공동구매·주문·알림 관리
- **관리자:** 운영자 신청 심사, 결제 복구 내역 조회
- **주기 작업:** 예약 공동구매 시작·마감, 결제 대기 주문 만료 확인, 실패한 취소·환불 재시도, 가상 배송 상태 변경과 배송 완료 시 포인트 적립

API 경로와 비즈니스 규칙은 [API 명세](docs/group-buy-api.md)와 [도메인 명세](docs/group-buy-domain.md)를 참고한다.

## 아키텍처

![공구공구 시스템 아키텍처](docs/images/system-architecture.png)

아이콘 출처: [Simple Icons](https://simpleicons.org/) · [Devicon](https://github.com/devicons/devicon) · [AWS Architecture Icons](https://aws.amazon.com/architecture/icons/)

- `Controller`는 HTTP 요청을 받고, `Service`가 비즈니스 규칙을 처리하며, `Repository`가 MySQL 데이터에 접근한다.
- 코드는 `auth`, `product`, `groupbuy`, `order`, `payment` 등 기능별 패키지로 나뉜다.
- `Scheduler`는 예약 공동구매·주문 만료·취소 재시도·가상 배송을 주기적으로 처리한다. `Flyway`는 애플리케이션 시작 시 DB 마이그레이션을 적용한다.
- 결제 연동은 `TossGateway`를 통해 외부 Toss 테스트 API를 호출한다. 배포 구성은 [ADR-0016](docs/adr/0016-2026-12-25-split-ec2-ghcr-deployment.md)에 기록되어 있다.

## 실행 전 준비

- JDK 21
- Docker Compose (로컬 MySQL 실행 시)

## 로컬 실행

1. `.env.example`을 `.env`로 복사하고 `DB_PASSWORD`, `DB_ROOT_PASSWORD`를 서로 다른 로컬 비밀번호로 변경한다.
2. MySQL을 시작하고 `.env`를 현재 셸에 불러온다.
3. 애플리케이션을 실행한 뒤 `http://localhost:8080/actuator/health`에서 상태를 확인한다.

```sh
cp .env.example .env
# .env의 DB_PASSWORD와 DB_ROOT_PASSWORD를 변경한 다음 실행
docker compose up -d --wait db
set -a
. ./.env
set +a
./gradlew bootRun
```

로컬 MySQL을 이미 사용 중이면 Compose 단계 대신 `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`를 해당 서버에 맞게 설정한다. 애플리케이션 시작 시 Flyway 마이그레이션이 적용된다.

## 환경 설정

설정 예시는 [`.env.example`](.env.example)에 있다. 실제 비밀번호와 키가 들어 있는 `.env`는 커밋하지 않는다.

| 변수 | 용도 |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | 애플리케이션의 MySQL 연결 |
| `DB_ROOT_PASSWORD` | Compose로 실행하는 MySQL의 관리자 비밀번호 |
| `TOSS_SECRET_KEY` | Toss 테스트 결제를 사용할 때만 설정하는 `test_sk_` 시크릿 키 |
| `DEMO_LOGIN_ENABLED` | 시연용 로그인 사용 여부. 기본값 `false` |
| `PURCHASE_REWARD_RATE_BPS` | 구매 포인트 적립률. 기본값 `100` (1%) |

회원가입 포인트 기본값은 3,000점이며 `SIGNUP_BONUS_POINTS`로 변경할 수 있다.

## 검증

```sh
./gradlew check
```

테스트에 MySQL 8.4 Testcontainers를 사용하므로 실행 중인 Docker가 필요하다.

## DB 스키마 변경

Flyway가 [`src/main/resources/db/migration/`](src/main/resources/db/migration/)의 버전 SQL을 순서대로 적용한다. 이미 적용한 SQL은 수정하지 않고 새 버전을 추가한다. Hibernate는 `validate`로 설정되어 스키마를 자동 생성하거나 변경하지 않는다. 설계 배경은 [ADR](docs/adr/README.md)을 참고한다.

## 관련 문서

- [API 명세](docs/group-buy-api.md) · [도메인 명세](docs/group-buy-domain.md) · [ADR](docs/adr/README.md)
- [Docker 실행 안내](deploy/README.md) · [EC2 배포 안내](deploy/README-ec2.md)
- [개발·이슈·PR 작업 규칙](AGENTS.md)

## 일반 판매 추가

일반 상품 바로 구매는 기존 주문·결제·배송·취소·반품·환불·복구를 공유한다. 상품 일반 판매가·판매 여부와 공통 상품 재고를 사용하며 결제 확정 직후 가상 배송을 요청한다. 공구는 기존처럼 성공 확정 후 배송을 요청한다. V19는 기존 주문과 알림에 상품 참조를 보정하고 공구 이력을 유지한다. 정책과 API는 [도메인 명세](docs/group-buy-domain.md), [API 명세](docs/group-buy-api.md), [ADR-0019](docs/adr/0019-2026-12-28-shared-purchase-orders.md), [ADR-0020](docs/adr/0020-2026-12-28-direct-sale-product-history.md)를 따른다.

일반 구매와 공동구매는 상품 재고를 공유한다. 공구 목표·최대 수량은 별도의 모집 조건이며 재고 배정량이 아니다. 운영자는 상품 상세의 공통 재고를 설정해야 한다. V20은 기존 결제 대기 공구 확보 수량만 이관하고 공구 최대 수량을 가용 재고로 환산하지 않는다. 적용 전 구버전 주문 처리·스케줄러를 중단하고 남은 판매 재고를 확인한다. 자세한 정책은 [ADR-0021](docs/adr/0021-2026-12-28-shared-product-inventory.md)을 따른다.
