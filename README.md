# 공구공구 백엔드

공동구매 서비스의 Spring Boot 백엔드 기본 프로젝트다. 현재는 실행 환경과 MySQL 연결, Flyway 마이그레이션 기본 설정만 구성되어 있으며, API와 비즈니스 기능은 아직 구현되지 않았다. 기능 명세는 [도메인](docs/group-buy-domain.md), [API](docs/group-buy-api.md) 문서를 참고한다. 설계 결정은 [ADR](docs/adr/README.md)에 기록한다.

## 개발 에이전트 작업 규칙

[AGENTS.md](AGENTS.md)가 작업 절차를 정의하고, `.agents/skills/`에 백엔드 기능 구현·버그 수정·리뷰·CI 분석 스킬의 실제 지침을 보관한다. 이 파일들을 커밋하면 저장소를 복제할 때 작업 규칙도 함께 제공된다. 에이전트 실행 프로그램과 개인 계정 설정은 별도로 준비해야 한다.

## 필요 환경

- JDK 21
- Docker Compose (로컬 MySQL을 사용할 때)

## 로컬 실행

1. `.env.example`을 `.env`로 복사하고 `DB_PASSWORD`, `DB_ROOT_PASSWORD`를 서로 다른 로컬 비밀번호로 바꾼다.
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

현재는 기능 테스트가 없다. 기능 구현 시 해당 규칙과 주요 흐름을 검증하는 테스트를 추가한다. Hibernate는 `validate`로 설정되어 있어 스키마를 생성하거나 변경하지 않는다.

## DB 스키마 변경

Flyway가 애플리케이션 시작 시 `src/main/resources/db/migration/`의 버전 SQL을 순서대로 적용한다. 첫 테이블을 구현할 때 `V1__create_...sql`을 추가한다. 현재는 엔티티와 테이블이 없어 마이그레이션 SQL을 만들지 않았다.

한 번 DB에 적용한 버전 SQL은 수정하지 않고, 변경이 필요하면 다음 버전 SQL을 추가한다. 새 SQL을 추가한 뒤에는 로컬 MySQL에서 애플리케이션을 시작해 적용 결과와 `/actuator/health`를 확인한다. CI의 `./gradlew check`만으로는 MySQL 마이그레이션을 검증할 수 없다.
