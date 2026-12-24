# 공구공구 백엔드 작업 지침

이 파일과 `.agents/skills/`는 저장소에 포함된 개발 에이전트 작업 규칙이다. 사용자 공통 규칙이 제공되면 함께 적용한다.

## 현재 프로젝트

- Java 21, Spring Boot 3.5, Gradle 8.14.2, MySQL 8.4를 사용한다.
- 현재는 단일 Spring Boot 애플리케이션이다. 기능별 패키지는 기능 구현 시 필요한 범위에서 만든다.
- API와 비즈니스 규칙은 `docs/group-buy-api.md`, `docs/group-buy-domain.md`에 초안으로 정리되어 있다. 구현 전에 관련 항목과 미결정 사항을 확인한다.
- 설계 결정을 기록할 때는 [ADR 작성 규칙](docs/adr/README.md)과 [템플릿](docs/adr/TEMPLATE.md)을 따른다. 기능 구현 전에는 관련 ADR의 상태와 결정 내용을 확인한다.
- 다른 저장소의 코드나 API를 복사하지 않는다.

## 작업 원칙

- 기능이나 구조를 실질적으로 변경하기 전에 구현 방향, 변경 범위와 제외 범위를 공유하고 승인을 받는다.
- API 명세, 관련 ADR과 기존 코드를 먼저 확인한다.
- 요청받지 않은 기능, 리팩토링이나 선제적인 추상화를 추가하지 않는다.
- 변경 범위는 최소화하고 필요한 테스트와 문서만 함께 수정한다.
- 테스트는 비즈니스 로직, 예외 상황과 주요 사용자 흐름을 중심으로 작성한다. 실패한 테스트를 삭제하거나 비활성화해 통과시키지 않는다.
- 민감정보, API 키와 개인정보를 코드, 로그, 응답이나 커밋에 노출하지 않는다. `.env`는 커밋하지 않는다.
- 커밋 메시지는 `타입: 한국어 설명` 형식으로 작성한다. `main`, `dev`에 직접 커밋하지 않으며 강제 푸시를 하지 않는다.

## 작업 스킬

다음 스킬의 실제 지침은 이 저장소에 있다. 도구가 스킬을 자동으로 표시하지 않아도 해당 `SKILL.md`를 직접 읽고 적용한다.

- 백엔드 기능 구현: [backend-feature](.agents/skills/backend-feature/SKILL.md)
- 버그 수정: [bug-fix](.agents/skills/bug-fix/SKILL.md)
- 자체 점검·PR 리뷰: [code-review](.agents/skills/code-review/SKILL.md)
- CI 실패 분석: [ci-failure-analysis](.agents/skills/ci-failure-analysis/SKILL.md)

## 이슈와 PR

- 작업 성격에 따라 [기능·설계](.github/ISSUE_TEMPLATE/01-feature.md), [버그](.github/ISSUE_TEMPLATE/02-bug.md), [문서](.github/ISSUE_TEMPLATE/03-docs.md), [배포·인프라](.github/ISSUE_TEMPLATE/04-deployment.md) 이슈 템플릿으로 범위와 완료 조건을 기록하거나 기존 이슈를 확인한다. 기능에 필요한 문서 변경은 같은 기능 이슈에 포함할 수 있다.
- 이슈와 PR 제목은 `feat:`, `fix:`, `docs:`, `chore:` 중 작업에 맞는 접두어와 구체적인 한국어 결과로 쓴다. 배포·인프라 작업은 `chore:`를 사용한다. 이슈 번호는 제목 대신 PR 본문에 연결한다.
- 이슈와 PR 본문은 한국어로 작성한다. 코드 식별자, API 경로, 명령어와 오류 원문은 필요한 경우 그대로 적는다.
- `main`을 기준 브랜치로 사용한다. 작업 종류에 맞춰 `feat/<이슈번호>-주제`, `fix/<이슈번호>-주제`, `docs/<이슈번호>-주제`, `chore/<이슈번호>-주제` 형식의 작업 브랜치를 만들고 `main`에 직접 커밋하거나 푸시하지 않는다. `main`을 삭제하지 않으며 어느 브랜치에도 강제 푸시하지 않는다.
- 변경과 검증 후 [PR 템플릿](.github/pull_request_template.md)에 이슈 연결, 관련 명세·ADR, 검증 결과를 적고 `main` 대상 Draft PR로 연다. [CI](.github/workflows/ci.yml) 결과를 확인하고 리뷰와 필수 검증이 끝나기 전에는 병합하지 않는다.

## 로컬 검증

- JDK 21과 실행 중인 Docker에서 `./gradlew check`로 빌드와 MySQL Testcontainers 테스트를 검증한다.
- DB 연동 검증은 `.env`를 구성하고 `docker compose up -d --wait db` 후 `./gradlew bootRun`으로 실행하여 `/actuator/health`를 확인한다.
- Hibernate의 스키마 자동 생성·변경은 허용하지 않는다. 스키마 변경은 `src/main/resources/db/migration/`의 Flyway 버전 SQL로 관리하고, Hibernate는 `validate`를 유지한다. `V1`은 회원·가입 포인트 테이블을 생성한다. 적용된 마이그레이션은 수정하지 않고 새 버전으로 변경한다.
- 모든 JPA `@Entity`는 `common.entity.BaseEntity`를 상속한다. 생성·수정 시각은 BaseEntity의 Hibernate `@CreationTimestamp`, `@UpdateTimestamp`로 관리하고 새 테이블의 Flyway SQL에도 `created_at`, `updated_at`을 포함한다. 엔티티의 getter와 JPA용 기본 생성자는 Lombok을 사용하고 상태 변경은 의미 있는 메서드로 표현한다.
