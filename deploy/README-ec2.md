# AWS EC2 배포

단일 EC2에서 Docker Compose로 Spring Boot, MySQL 8.4, Caddy를 실행한다. Caddy가 HTTPS를 처리하고 애플리케이션과 MySQL 포트는 외부에 공개하지 않는다. GitHub Actions의 자체 호스팅 러너가 같은 EC2에서 `main` 배포를 실행한다.

## 준비

- Docker Engine, Compose 플러그인, `curl`이 설치된 Linux ARM64 EC2, 데이터를 보관할 EBS 볼륨, 인스턴스에 연결할 고정 공인 IP가 필요하다. 이미지 빌드와 MySQL을 같은 서버에서 실행하므로 메모리는 최소 4GiB로 시작하고 실제 사용량을 확인한다.
- API용 도메인의 A 레코드를 EC2의 고정 공인 IP로 연결한다. 보안 그룹은 HTTP 80, HTTPS 443만 인터넷에 열고 SSH 22는 관리자 접속 IP로 제한한다. 3306과 8080은 열지 않는다.
- 저장소를 비공개로 유지하고 `main`에 리뷰와 CI 통과를 요구한다. 자체 호스팅 러너는 저장소 코드에 Docker 권한을 주므로, 신뢰하지 않는 PR이 이 러너에서 실행되지 않도록 GitHub의 러너 접근 범위를 확인한다.
- Docker Compose를 실행할 러너 사용자는 Docker 소켓 접근 권한을 가진다. 이 권한은 서버 관리자 권한에 준하므로 전용 계정과 저장소 전용 러너를 사용한다.

## 러너와 배포 디렉터리

1. EC2에 전용 Linux 계정을 만들고 Docker 그룹에 추가한다. 그룹 변경 후 해당 계정의 세션을 새로 시작한다.
2. `/opt/gonggu/deploy`를 러너 계정 소유로 만들고 `/opt/gonggu/deploy/.env`를 직접 작성한다. [예시](.env.prod.example)의 `API_DOMAIN`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`를 실제 값으로 채운다. 두 비밀번호는 서로 달라야 한다. `TOSS_SECRET_KEY`는 Toss 테스트 결제를 사용할 때만 설정한다. 파일 권한은 `600`으로 제한한다. 이 파일을 GitHub 저장소나 Actions 로그에 올리지 않는다.

공개 체험 로그인은 배포 Compose에서 기본 활성화된다. 배포 DB의 회원 ID 1이 `OPERATOR`, ID 3이 `MEMBER`인 전용 체험 계정이어야 한다. 계정이 없거나 역할이 다르면 체험 로그인은 `503`으로 실패한다. 공개 체험을 중단할 때는 서버 `.env`에 `DEMO_LOGIN_ENABLED=false`를 설정하고 앱을 재시작한다. 체험 계정에는 실제 개인정보를 넣지 않는다.
3. GitHub 저장소의 **Settings → Actions → Runners → New self-hosted runner**에서 Linux ARM64 명령을 받아 전용 계정으로 등록한다. 등록할 때 사용자 지정 라벨 `gonggu-production`을 추가한다. 등록 토큰과 러너 설치 파일은 저장소에 보관하지 않는다.
4. 같은 화면의 안내에 따라 러너를 서비스로 설치·시작하고 온라인 상태를 확인한다. 러너가 온라인이 아니면 배포 작업은 대기한다.
5. GitHub의 `production` Environment에서 배포 브랜치를 `main`으로 제한한다. 필요한 경우 승인자를 지정한다. 러너·도메인·백업 준비가 끝난 뒤 저장소 Actions 변수 `ENABLE_PRODUCTION_DEPLOY`를 `true`로 설정한다. 변수가 없거나 다른 값이면 배포 작업은 건너뛴다.

계정과 디렉터리 준비 예시(관리자 계정에서 실행):

```sh
sudo useradd --create-home --shell /bin/bash gonggu-runner
sudo usermod -aG docker gonggu-runner
sudo install -d -m 700 -o gonggu-runner -g gonggu-runner /opt/gonggu/deploy
sudo install -m 600 -o gonggu-runner -g gonggu-runner /dev/null /opt/gonggu/deploy/.env
sudoedit /opt/gonggu/deploy/.env
```

GitHub 화면의 다운로드·등록 명령은 `gonggu-runner`로 실행한다. 등록을 마친 후 해당 러너 디렉터리에서 `sudo ./svc.sh install gonggu-runner`와 `sudo ./svc.sh start`를 실행한다.

러너 계정으로 확인할 항목:

```sh
docker info
docker compose version
test -r /opt/gonggu/deploy/.env
test -w /opt/gonggu/deploy
```

관리자 로그인 계정에서 `docker info`가 소켓 권한 오류를 내더라도 러너 계정의 Docker 접근을 별도로 확인한다. `sudo docker info`로 데몬 상태를 확인할 수 있다. 러너 계정을 `docker` 그룹에 추가한 뒤 새 로그인 세션에서 `groups`에 `docker`가 표시되고 `docker info`가 성공해야 배포 작업을 실행할 수 있다.

## 자동 배포

PR에서는 GitHub 호스팅 러너가 `./gradlew check`를 실행한다. `main` 푸시나 `main`에서 수동 실행한 워크플로에서 같은 검증이 성공하고 `ENABLE_PRODUCTION_DEPLOY=true`일 때만 `deploy` 작업이 EC2 러너에서 시작된다. 러너는 해당 커밋으로 앱 이미지를 빌드하고 Compose/Caddy 설정을 `/opt/gonggu/deploy`에 복사한다. 서버의 `.env`는 덮어쓰지 않는다. Compose가 DB와 앱 헬스체크를 기다린 뒤 HTTPS `/actuator/health`를 확인한다. 첫 인증서 발급은 DNS 전파 상태에 따라 시간이 걸릴 수 있다. 준비가 끝나면 GitHub Actions 화면에서 이 워크플로를 `main` 기준으로 수동 실행해 첫 배포를 시작한다.

배포 전에는 DB가 있는 EBS 볼륨의 스냅샷을 만들고 적용할 Git 커밋을 기록한다. 자동 배포가 이미 켜져 있다면 스냅샷 주기와 복원 절차를 먼저 운영 방식에 맞게 마련한다. MySQL 데이터는 `mysql_data` 볼륨에 남는다.

## 이후 배포와 복구

Actions의 `deploy` 작업과 서버의 `APP_IMAGE_TAG=<배포_커밋_SHA> docker compose --env-file /opt/gonggu/deploy/.env -f /opt/gonggu/deploy/compose.prod.yaml ps`로 상태를 확인한다. `down -v`와 `volume rm`은 운영 DB를 삭제하므로 사용하지 않는다.

앱만 되돌릴 때는 이전 커밋의 이미지가 서버에 남아 있는지 확인하고, 러너 계정으로 `APP_IMAGE_TAG=<이전_커밋_SHA> docker compose --env-file /opt/gonggu/deploy/.env -f /opt/gonggu/deploy/compose.prod.yaml up -d --no-build --wait`를 실행한다. 이미지가 없으면 이전 커밋을 다시 빌드해야 한다. 이미 적용된 Flyway SQL은 되돌아가지 않으므로 스키마가 바뀐 배포는 앱 롤백만으로 복구할 수 없다. 스냅샷 복원 절차와 데이터 손실 범위를 확인한 뒤 복구해야 한다.

## 현재 제약

- MySQL 데이터와 상품 이미지가 같은 EC2의 EBS에 있다. 서버·볼륨 장애에 대비한 정기 백업과 복원 검증이 별도로 필요하다.
- 세션은 애플리케이션 메모리에 있어 앱 재시작 때 로그인이 풀린다. 앱 인스턴스를 여러 개로 늘리려면 세션 공유 방식을 먼저 결정해야 한다.
- Vercel에서 제공하는 별도 도메인으로 브라우저가 API를 직접 호출하면 현재 `SameSite=Lax` 세션 쿠키가 전송되지 않을 수 있다. 프론트 배포 시 동일 사이트 도메인을 쓰거나 Vercel의 같은 출처 `/api` 프록시 경로를 구성하고 로그인·CSRF 흐름을 검증한다.
