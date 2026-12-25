# ADR-0016: DB·앱 EC2 분리와 GHCR 이미지 배포

- 작성일: 2026-12-25
- 상태: ACCEPTED
- 결정일: 2026-12-25
- 관련 명세: [도메인 명세](../group-buy-domain.md), [API 명세](../group-buy-api.md)
- 관련 구현: [DB Compose](../../deploy/compose.db.yaml), [앱 Compose](../../deploy/compose.prod.yaml), [CI/CD](../../.github/workflows/ci.yml), [배포 안내](../../deploy/README-ec2.md)
- 대체 관계: [ADR-0012](0012-2026-12-24-single-ec2-docker-deployment.md)를 대체

## 맥락

기존 배포안은 한 EC2의 Docker 네트워크에서 MySQL, Spring Boot, Caddy를 실행하고 앱 이미지를 그 서버에서 빌드한다. DB와 앱을 다른 EC2로 분리하고 앱 서버의 빌드 부하를 없애기로 했다. 앱 서버는 Linux ARM64를 사용하며 DB는 기존 데이터를 옮기지 않고 새로 시작한다.

## 결정

DB EC2는 MySQL 컨테이너와 영속 볼륨을 운영한다. 앱 EC2는 Spring Boot와 Caddy 컨테이너만 실행하며 VPC 내부의 DB 사설 주소로 접속한다. GitHub 제공 ARM64 러너가 검증 후 앱 이미지를 빌드해 GHCR에 커밋 SHA 태그로 게시한다. 앱 EC2의 자체 호스팅 러너는 이미지를 받아 Compose로 배포한다. DB 시작·백업·복구는 앱 배포 워크플로와 분리한다. 전환 준비가 끝날 때까지 새 배포 활성화 변수를 꺼 둔다.

## 검토한 대안과 선택 이유

앱 EC2에서 소스를 체크아웃하고 이미지를 빌드하는 기존 방식은 별도 레지스트리가 필요 없지만 운영 서버의 CPU·메모리를 빌드에 사용한다. Java를 호스트 프로세스로 직접 실행하는 방식도 검토했으나 기존 Docker 실행 흐름을 유지하기로 했다. GHCR을 사용하면 CI에서 만든 동일한 이미지를 배포·재사용할 수 있다.

## 결과와 제약

DB와 앱 사이의 3306 연결은 VPC 사설망과 보안 그룹으로 앱 EC2에서만 허용해야 한다. DB의 볼륨은 DB EC2에만 존재하며 백업·복원은 별도 운영 절차가 필요하다. GHCR 게시와 앱 EC2의 비공개 이미지 다운로드에는 GitHub 토큰 권한이 필요하다. GitHub 제공 러너의 실행 시간은 저장소 요금제의 Actions 사용량에 포함된다. 앱 재시작 시 메모리 세션이 종료되고 Flyway 스키마 변경은 앱 이미지 롤백만으로 되돌릴 수 없다.

## 검증 및 재검토 조건

ARM64 이미지 빌드·게시·다운로드, DB 사설망 접속, 신규 DB의 Flyway 적용, HTTPS 헬스체크 및 로그인·CSRF 흐름을 확인한다. 새 DB의 백업 설정과 접속을 확인한 후 자동 배포를 켠다. 고가용성 또는 DB 관리 부담이 커지면 RDS 등의 대안을 다시 검토한다.
