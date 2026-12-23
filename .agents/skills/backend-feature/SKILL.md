---
name: backend-feature
description: Implement or change a layered Spring backend feature while preserving repository conventions and using the smallest justified design.
---

# 백엔드 기능 구현

## 설계 규칙

- 객체지향 설계와 KISS, YAGNI, DRY 원칙을 따르되 원칙을 이유로 불필요한 구조를 추가하지 않는다.
- 기본 흐름은 `Controller → Service → Domain → Repository`로 유지한다.
- Controller는 요청 검증, HTTP 처리와 응답 변환만 담당한다.
- Service는 트랜잭션과 객체 간 흐름을 조율한다.
- 핵심 비즈니스 규칙은 Domain에 두고 Repository는 데이터 접근만 담당한다.
- Setter를 사용하지 않고 상태 변경을 의미 있는 메서드로 표현한다.
- 요청 DTO, 응답 DTO와 Domain을 분리하며 Domain을 API 응답으로 직접 노출하지 않는다.
- 단순 DTO 변환은 정적 팩토리 메서드를 우선하고 별도 Mapper는 변환 규칙이 복잡할 때만 만든다.
- 기존 공통 예외 응답과 도메인별 `ErrorCode` 규칙을 따른다.
- 로그에는 필요한 추적 정보만 남기고 민감정보를 기록하지 않는다.

## 작업 절차

1. API 명세, 관련 ADR과 기존 패키지 구조를 확인한다.
2. 구현 범위와 제외 범위, 영향받는 API, 도메인과 테스트를 정리한다.
3. 구현 방향을 공유하고 승인을 받은 뒤 코드를 수정한다.
4. 각 계층의 책임을 나눠 필요한 코드만 구현한다.
5. 계층별 테스트는 다음 기준으로 선택한다.
   - Domain·Service: Spring Context 없는 단위 테스트를 우선하고 Repository와 외부 API Client는 대역으로 교체한다.
   - Controller: `@WebMvcTest`와 `MockMvc`를 사용하는 슬라이스 테스트로 HTTP 경계를 검증한다.
   - Repository: 직접 작성한 쿼리나 중요한 DB 동작이 있을 때만 `@DataJpaTest`와 프로젝트의 실제 DB에 맞는 Testcontainers를 사용한다.
   - 핵심 API 흐름: 프로젝트가 사용하는 인수 테스트 도구와 Testcontainers로 검증한다.
   - 외부 API: 실제 서버를 호출하지 않고 프로젝트의 Mock 서버 도구로 검증한다.
6. 단순 getter, 단순 DTO, 기본 CRUD와 그대로 위임하는 코드는 별도 테스트하지 않는다.
7. 저장소가 정의한 포맷 검사와 관련 테스트를 실행하고 PR 전 전체 빌드를 실행한다.

승인받지 않은 기능·리팩토링, Controller의 비즈니스 로직, Domain의 직접 응답 노출, 실패 테스트 삭제·비활성화와 검증 우회는 금지한다.
