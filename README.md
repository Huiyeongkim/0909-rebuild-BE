# 공구공구 백엔드

공동구매 서비스의 Spring Boot 백엔드 프로젝트다. 현재는 MySQL, Flyway, 이메일 회원가입과 세션 로그인·로그아웃, 운영자 자격 신청·승인·반려·재신청, 회원 배송지·포인트 조회, 운영자 상품·이미지 관리, 공동구매 초안·공개·검색·자동 마감, 주문 생성·포인트/Toss 테스트 결제, 주문 취소·반품·환불, 가상 배송과 운영자 알림을 제공한다. 기능 명세는 [도메인](docs/group-buy-domain.md), [API](docs/group-buy-api.md) 문서를 참고한다. 설계 결정은 [ADR](docs/adr/README.md)에 기록한다.

## 개발 에이전트 작업 규칙

[AGENTS.md](AGENTS.md)가 작업 절차를 정의하고, `.agents/skills/`에 백엔드 기능 구현·버그 수정·리뷰·CI 분석 스킬의 실제 지침을 보관한다. 이 파일들을 커밋하면 저장소를 복제할 때 작업 규칙도 함께 제공된다. 에이전트 실행 프로그램과 개인 계정 설정은 별도로 준비해야 한다.

## 필요 환경

- JDK 21
- Docker Compose (로컬 MySQL을 사용할 때)

백엔드와 MySQL을 Docker Compose로 실행하는 방법은 [Docker 실행 안내](deploy/README.md)를 참고한다.
AWS EC2 자동 배포 준비와 복구 방법은 [EC2 배포 안내](deploy/README-ec2.md)를 참고한다.

## 로컬 실행

1. `.env.example`을 `.env`로 복사하고 `DB_PASSWORD`, `DB_ROOT_PASSWORD`를 서로 다른 로컬 비밀번호로 바꾼다. Toss 테스트 결제를 검증할 때만 `TOSS_SECRET_KEY`에 `test_sk_`로 시작하는 API 개별 연동 시크릿 키를 넣는다.
2. JDK 21이 선택된 셸에서 `docker compose up -d --wait db`로 MySQL을 시작한다.
3. 같은 셸에서 `.env`를 환경 변수로 불러온 뒤 `./gradlew bootRun`을 실행한다.
4. 시작 시 Flyway가 적용할 SQL을 확인한다. `http://localhost:8080/actuator/health`에서 DB를 포함한 애플리케이션 상태를 확인한다.

macOS/Linux 셸 예시:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
cp .env.example .env
# .env의 비밀번호를 변경한 다음 실행
docker compose up -d --wait db
set -a
. ./.env
set +a
./gradlew bootRun
```

로컬 MySQL을 이미 실행 중이라면 Compose 단계 대신 `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`를 해당 서버 값으로 설정하면 된다.

## 검증

```sh
./gradlew check
```

가입·로그인과 운영자 신청·승인 테스트는 MySQL 8.4 Testcontainers를 사용하므로 `./gradlew check`에는 실행 중인 Docker가 필요하다. Hibernate는 `validate`로 설정되어 있어 스키마를 생성하거나 변경하지 않는다.

## DB 스키마 변경

Flyway가 애플리케이션 시작 시 `src/main/resources/db/migration/`의 버전 SQL을 순서대로 적용한다. `V1`은 회원과 가입 포인트 이력 테이블을 생성한다. `V2`는 기존 행의 생성 시각으로 수정 시각을 채우고 두 테이블에 `updated_at`을 추가한다. `V3`는 운영자 신청 테이블, `V4`는 상품·이미지 테이블, `V5`는 회원 배송지 테이블, `V6`는 공동구매 테이블을 생성한다. `V7`은 회원의 확보 중 포인트 컬럼과 거래 이력 조회 인덱스를 추가한다. `V8`은 공동구매의 확보 수량과 주문 테이블, `V9`는 Toss 결제 키 컬럼, `V10`은 운영자 알림 테이블, `V11`은 주문의 가상 배송 상태와 다음 전환 시각, `V12`는 운영자 재신청 이력, `V13`은 배송 완료 시각과 반품 상태, `V14`는 주문 복구 일정과 실패 기록을 추가한다. 모든 JPA 엔티티는 공통 `BaseEntity`를 상속하고 Hibernate의 생성·수정 시각 애노테이션을 사용한다.

한 번 DB에 적용한 버전 SQL은 수정하지 않고, 변경이 필요하면 다음 버전 SQL을 추가한다. 새 SQL을 추가한 뒤에는 로컬 MySQL에서 애플리케이션을 시작해 적용 결과와 `/actuator/health`를 확인한다. 현재 CI는 MySQL Testcontainers 테스트로 `V1` 적용도 검증한다.

## 회원가입과 로그인

가입 포인트는 기본 3,000점이고 `SIGNUP_BONUS_POINTS` 환경 변수로 바꿀 수 있다. 배송 완료 후 구매 포인트 적립률은 Toss 결제액의 기본 1%이며 `PURCHASE_REWARD_RATE_BPS=100`으로 설정한다(100bp = 1%). 포인트 전액 결제는 구매 적립이 없다. 첫 버전의 포인트는 유효기간 없이 유지하며 자동 소멸하지 않는다. 비밀번호는 해시로 저장한다. 첫 관리자 권한은 일반 회원으로 가입한 뒤 사용자가 DB에서 `members.role`을 `ADMIN`으로 변경하고 다시 로그인해 적용한다.

브라우저 클라이언트는 `GET /auth/csrf`에서 받은 토큰과 세션 쿠키를 보관하고, `POST /auth/signup`, `POST /auth/login`, `POST /auth/logout` 요청에 `X-CSRF-TOKEN` 헤더를 보낸다. 로그인과 로그아웃 이후에는 CSRF 토큰을 다시 조회한다. 세션 쿠키는 `HttpOnly`, `SameSite=Lax`로 설정된다. 운영 배포에서는 HTTPS와 `Secure` 쿠키 설정을 확인한다.

## 운영자 자격 신청과 승인

로그인 회원은 `POST /operator-applications`로 신청하고 `GET /operator-applications/me`에서 최근 상태, `GET /operator-applications/me/history`에서 본인 이력을 확인한다. 관리자는 신청을 승인하거나 최대 500자의 사유를 적어 반려한다. 반려된 회원은 즉시 재신청할 수 있고 이전 신청은 이력으로 남는다. 승인된 회원은 다시 로그인해야 새 `OPERATOR` 역할이 세션에 적용된다.

## 상품과 이미지

승인된 운영자는 본인 상품을 등록·조회·수정하고 대표 이미지 1개와 상세 이미지를 DB에 저장한다. 이미지 업로드는 JPEG·PNG·WebP, 파일당 최대 5MB로 제한한다. 이미지 조회 경로는 현재 운영자 본인에게만 열려 있다. 공개 공동구매에 연결된 상품의 수정·이미지 삭제 정책은 공동구매 기능에서 정한다.
