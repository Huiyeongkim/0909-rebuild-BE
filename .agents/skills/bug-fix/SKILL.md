---
name: bug-fix
description: Reproduce and fix a software defect with a focused regression test, root-cause analysis, and the smallest behavior-preserving change.
---

# 버그 수정

1. 보고된 증상, 기대 동작과 재현 조건을 확인한다.
2. 관련 명세, 최근 변경과 호출 경로를 확인하고 영향 범위를 정리한다.
3. 가능하면 수정 전에 실패를 재현하는 가장 작은 회귀 테스트를 추가한다.
4. 증상이 아니라 공통 원인을 한 곳에서 최소 범위로 수정한다.
5. 기존 API, 데이터와 정상 동작을 유지하고 요청받지 않은 리팩토링을 섞지 않는다.
6. 회귀 테스트와 영향받는 기존 검증을 실행한다.
7. 결과에 원인, 수정 내용, 재현·검증 명령과 남은 위험을 기록한다.

재현 없이 추측으로 수정하거나 테스트를 삭제·비활성화하고, 검증을 완화하거나 오류를 숨겨 통과시키지 않는다.
