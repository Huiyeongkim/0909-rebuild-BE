# ADR-0001: Flyway로 MySQL 스키마 변경 관리

- 작성일: 2026-12-24
- 상태: ACCEPTED
- 결정일: 2026-12-24
- 관련 명세: [도메인 명세](../group-buy-domain.md), [API 명세](../group-buy-api.md)
- 관련 구현: [Gradle 의존성](../../build.gradle), [실행 안내](../../README.md)
- 대체 관계: 없음

## 맥락

공동구매 서비스는 MySQL을 사용하며 현재 Hibernate `validate`로 스키마 자동 생성을 막고 있다. 회원, 주문, 결제, 포인트 기능을 구현하면서 테이블 변경을 재현할 방법이 필요하다. 현재는 엔티티와 서비스 테이블이 없다.

## 결정

스키마 변경은 Flyway 버전 SQL로 관리한다. Spring Boot가 애플리케이션 시작 시 `src/main/resources/db/migration/`의 SQL을 적용하고 Hibernate는 `validate`를 유지한다. 첫 테이블을 구현할 때 `V1__...sql`을 작성한다.

## 검토한 대안과 선택 이유

Hibernate의 `update`는 엔티티 변경에 따른 DDL을 기록으로 남기기 어려워 사용하지 않는다. SQL을 수동 적용하는 방식은 환경마다 적용 순서와 누락 여부를 추적해야 한다. Flyway는 버전과 적용 이력을 함께 관리할 수 있어 선택했다.

## 결과와 제약

한 번 적용한 버전 SQL은 수정하지 않고 후속 버전 SQL을 추가한다. Spring Boot 3.5의 기본 Flyway 11.7.2는 MySQL 8.4 지원 미검증 경고가 있어 Flyway 11.15.0으로 버전을 지정한다. SQL 작성과 로컬 MySQL 검증이 필요하다. 현재 CI는 MySQL을 실행하지 않으므로 `./gradlew check`만으로는 마이그레이션의 실제 적용을 확인하지 못한다.

## 검증 및 재검토 조건

로컬 MySQL에서 애플리케이션을 시작하고 Flyway 적용 결과와 `/actuator/health`를 확인한다. 첫 테이블을 추가할 때 새 DB에서 `V1` 적용과 Hibernate `validate`를 함께 검증한다. 운영 배포 방식이 정해지면 마이그레이션 실행 시점과 실패 복구 절차를 다시 검토한다.
