---
name: ci-failure-analysis
description: Diagnose a CI failure, find its first actionable cause, and propose or implement the smallest in-scope fix without weakening verification.
---

# CI 실패 분석

1. 실패 로그에서 최초 실패 지점과 로컬 재현 명령을 확인한다.
2. 실패를 테스트, 포맷, 린트, 타입, 빌드 또는 환경 문제로 분류한다.
3. 원인 파일과 코드를 찾고 승인된 범위 안의 최소 수정안을 제시한다.
4. 실패 테스트 삭제·비활성화, 검증 완화나 무관한 리팩토링으로 우회하지 않는다.
5. 수정 후 실패한 검증과 직접 연관된 검증을 다시 실행한다.
6. 최종 보고에 원인, 수정 내용, 실행한 명령과 남은 환경 의존성을 기록한다.
