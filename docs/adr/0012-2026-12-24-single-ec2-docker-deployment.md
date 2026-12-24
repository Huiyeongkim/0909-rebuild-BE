# ADR-0012: 단일 EC2에서 Docker Compose로 백엔드 배포

- 작성일: 2026-12-24
- 상태: PROPOSED
- 결정일: 미정
- 관련 명세: [도메인 명세](../group-buy-domain.md), [API 명세](../group-buy-api.md)
- 관련 구현: [Dockerfile](../../Dockerfile), [Compose 구성](../../deploy/compose.prod.yaml), [CI/CD](../../.github/workflows/ci.yml), [배포 안내](../../deploy/README-ec2.md)
- 대체 관계: 없음

## 맥락

현재 서비스는 단일 Spring Boot 앱, MySQL 8.4, 서버 메모리 세션을 사용한다. 백엔드를 AWS에 Docker로 배포하고 이후 Vercel 프론트와 연결해야 한다. 초기 트래픽과 예산은 아직 확정되지 않았다.

## 결정

첫 배포안은 EC2 한 대에서 Docker Compose로 앱, MySQL, Caddy를 실행하는 것이다. 앱과 DB 포트는 외부에 열지 않고 Caddy가 HTTPS 요청을 앱에 전달한다. MySQL 데이터는 EBS에 연결된 Docker 볼륨에 보관한다. GitHub 자체 호스팅 러너를 같은 EC2에 설치하고 `main`의 CI가 성공한 뒤 배포한다. 러너와 운영 환경이 준비될 때까지 배포 변수로 실행을 차단한다. 실제 AWS 계정, 리전, 도메인을 확인한 뒤 이 결정을 확정한다.

## 검토한 대안과 선택 이유

ECS/Fargate와 RDS 조합도 검토했다. 서버와 DB를 분리해 운영할 수 있지만 초기 구성 요소와 고정 비용이 늘어난다. 현재 메모리 세션을 유지하는 단일 앱 단계에는 EC2 한 대가 단순하다. 서버에 MySQL을 함께 두는 대신 장애 범위가 커지는 점을 받아들이려면 백업과 복원 절차가 필요하다.

## 결과와 제약

앱 재시작 시 로그인 세션이 종료된다. EC2 또는 EBS 장애가 앱과 DB 모두에 영향을 줄 수 있다. 이미지와 주문 데이터가 DB에 있으므로 정기 스냅샷과 복원 검증이 필요하다. 배포 중 Flyway가 마이그레이션을 적용하며 스키마 변경을 단순 앱 롤백으로 되돌릴 수 없다. API 도메인과 DNS가 없으면 Caddy의 공개 HTTPS 인증서를 발급할 수 없다. 러너는 Docker 접근 권한을 가지므로 신뢰된 코드만 실행하도록 저장소와 브랜치 접근을 제한해야 한다.

## 검증 및 재검토 조건

Docker 이미지 빌드, MySQL·앱 헬스체크, 신규 DB에서 Flyway 적용, HTTPS 응답, 로그인·CSRF 동작을 확인한다. 트래픽 증가, 고가용성 요구 또는 운영 DB 분리 필요가 생기면 ECS/RDS 또는 다른 구성을 재검토한다.
