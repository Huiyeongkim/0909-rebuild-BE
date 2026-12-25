# AWS EC2 분리 배포

DB EC2에서 MySQL 8.4를, 앱 EC2에서 Spring Boot와 Caddy를 Docker Compose로 실행한다. GitHub 제공 ARM64 러너가 앱 이미지를 빌드해 GHCR에 게시하고, 앱 EC2의 자체 호스팅 러너가 해당 이미지를 받아 배포한다. DB EC2는 앱 배포 워크플로에서 변경하지 않는다.

## 네트워크와 사전 준비

- 두 EC2는 같은 VPC 등 사설망에서 통신할 수 있어야 한다. DB EC2의 보안 그룹은 TCP 3306을 **앱 EC2의 보안 그룹에서만** 허용한다. 인터넷에서 3306과 앱의 8080에는 접근할 수 없게 한다.
- DB EC2에는 Docker Engine, Compose 플러그인, 데이터용 EBS 볼륨과 안정적인 사설 주소가 필요하다. MySQL Docker 볼륨의 실제 저장 위치가 백업 대상 EBS에 놓였는지 확인한다. DB 사설 주소가 변경될 수 있다면 고정 사설 IP 또는 내부 DNS를 사용한다.
- 앱 EC2는 Linux ARM64, Docker Engine, Compose 플러그인과 curl이 필요하다. 앱 EC2의 보안 그룹은 인터넷에서 HTTP 80과 HTTPS 443을 허용하고 SSH 22는 관리자 접속 IP로 제한한다. API 도메인의 A 레코드는 앱 EC2의 고정 공인 IP를 가리킨다.
- 저장소의 main에는 리뷰와 CI 통과를 요구한다. 자체 호스팅 러너는 Docker 권한을 가지므로 전용 계정을 사용하고 신뢰하지 않는 PR이 이 러너에서 실행되지 않게 한다.

## DB EC2 준비

1. [DB Compose](compose.db.yaml)를 DB EC2의 `/opt/gonggu/db/compose.db.yaml`로 복사한다. DB EC2에는 앱 소스나 빌드 도구가 필요 없다.
2. 같은 디렉터리에 [DB 환경 변수 예시](.env.db.example)를 참고해 `.env`를 직접 작성하고 권한을 `600`으로 제한한다. `DB_BIND_ADDRESS`에는 DB EC2의 사설 IPv4 주소를 입력한다. `DB_PASSWORD`와 `DB_ROOT_PASSWORD`는 서로 다르게 설정한다. 실제 값은 저장소나 Actions 로그에 올리지 않는다.
3. DB EC2에서 다음 명령으로 시작하고 상태를 확인한다.

```sh
docker compose --env-file /opt/gonggu/db/.env -f /opt/gonggu/db/compose.db.yaml up -d --wait
docker compose --env-file /opt/gonggu/db/.env -f /opt/gonggu/db/compose.db.yaml ps
```

MySQL 데이터는 DB EC2의 `gonggu-database_mysql_data` 볼륨에 남는다. 운영 중 `down -v` 또는 `volume rm`을 실행하지 않는다. EBS 스냅샷과 복원 검증을 별도로 마련한다.

## 앱 EC2와 러너 준비

1. 앱 EC2에 Docker를 실행할 전용 계정을 만들고 Docker 그룹에 추가한다. 그룹 변경 후 새 로그인 세션에서 `docker info`가 성공하는지 확인한다.
2. `/opt/gonggu/deploy`를 러너 계정 소유로 만들고 [앱 환경 변수 예시](.env.prod.example)를 참고해 `/opt/gonggu/deploy/.env`를 직접 작성한다. `DB_HOST`에는 DB EC2의 사설 주소를, `DB_PASSWORD`에는 DB EC2의 앱 계정 비밀번호를 넣는다. `API_DOMAIN`을 설정하고 파일 권한을 `600`으로 제한한다. `DB_ROOT_PASSWORD`는 앱 EC2에 두지 않는다.

3. GitHub 저장소의 Settings → Actions → Runners에서 Linux ARM64 자체 호스팅 러너를 전용 계정으로 등록하고 사용자 지정 라벨 `gonggu-production`을 추가한다. 서비스로 시작한 뒤 온라인 상태를 확인한다.
4. GitHub의 `production` Environment에서 배포 브랜치를 `main`으로 제한한다. DB 접속, 백업, 도메인과 이전 작업을 검증한 뒤 Actions 변수 `ENABLE_SPLIT_EC2_DEPLOY`를 `true`로 설정한다. 변수가 없거나 다른 값이면 앱 배포를 건너뛴다.

공개 체험 로그인은 배포 Compose에서 기본 활성화된다. 배포 DB의 회원 ID 1이 `OPERATOR`, ID 3이 `MEMBER`인 전용 체험 계정이어야 한다. 계정이 없거나 역할이 다르면 체험 로그인은 `503`으로 실패한다. 공개 체험을 중단할 때는 앱 EC2의 `.env`에 `DEMO_LOGIN_ENABLED=false`를 설정하고 앱을 재시작한다. 체험 계정에는 실제 개인정보를 넣지 않는다.

러너 계정으로 `docker info`, `docker compose version`, `/opt/gonggu/deploy/.env` 읽기와 배포 디렉터리 쓰기 권한을 확인한다. Docker 소켓 접근 권한은 서버 관리자 권한에 준한다.

## 자동 배포

PR에서는 GitHub 제공 러너가 Gradle 검증을 실행한다. `main` 푸시 또는 `main`에서 수동 실행한 워크플로에서 검증이 성공하면 GitHub 제공 ARM64 러너가 이미지를 빌드해 `ghcr.io/소유자/저장소:커밋SHA` 이름으로 게시한다. `ENABLE_SPLIT_EC2_DEPLOY=true`일 때만 앱 EC2 러너가 해당 이미지를 다운로드하고 앱·Caddy Compose 파일을 갱신한 뒤 HTTPS `/actuator/health`를 확인한다. 비공개 이미지의 게시·다운로드에는 워크플로의 `GITHUB_TOKEN`을 사용한다. 첫 인증서 발급은 DNS 전파에 따라 시간이 걸릴 수 있다.

DB는 앱 배포 때 생성하거나 재시작하지 않는다. 앱 시작 시 Flyway가 DB 스키마를 적용한다. 스키마 변경이 포함된 배포 전에는 DB 스냅샷을 만들고 배포 커밋을 기록한다.

## 기존 단일 EC2에서 이전할 때

기존 DB에 운영 데이터가 있다면 새 DB EC2에 빈 MySQL을 시작하는 것만으로는 데이터가 이전되지 않는다. DB 백업과 복원, 앱 접속 확인, 데이터 검증 및 전환 시점의 쓰기 중단을 별도 계획으로 수행한다. 새 앱 배포가 기존 Compose의 DB 컨테이너와 `mysql_data` 볼륨을 자동으로 삭제하지는 않는다. 새 DB 검증 후 기존 DB를 수동으로 중지하고, 복구 가능성을 확인하기 전에는 기존 볼륨을 지우지 않는다. 이전이 끝날 때까지 `ENABLE_SPLIT_EC2_DEPLOY`를 켜지 않는다.

## 상태 확인과 복구

Actions의 `deploy` 작업과 앱 EC2에서 `APP_IMAGE=ghcr.io/소유자/저장소:배포커밋SHA`를 지정한 `docker compose ps`로 상태를 확인한다. 앱만 되돌릴 때는 이전 커밋의 이미지를 GHCR에서 받아 같은 `APP_IMAGE`로 Compose를 다시 실행한다. Flyway가 이미 적용한 SQL은 앱 이미지만 되돌려 복구할 수 없으므로 스키마 변경 시에는 DB 복원 절차와 데이터 손실 범위를 먼저 확인한다.

앱 재시작 시 메모리 세션이 종료된다. Vercel에서 다른 사이트 도메인으로 API를 직접 호출할 때는 현재 `SameSite=Lax` 쿠키가 전송되지 않을 수 있으므로 프론트 연결 시 로그인·CSRF 흐름을 검증한다.
