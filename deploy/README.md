# Docker 실행

Spring Boot 앱과 MySQL 8.4를 Docker Compose로 실행한다. MySQL 포트는 외부에 공개하지 않고, 앱 포트는 기본적으로 호스트의 `127.0.0.1:8080`에만 연결한다. HTTPS·도메인·AWS 자원 설정은 이 구성의 범위 밖이다.

## 시작

저장소 루트에서 `deploy/.env.example`을 복사하고 두 DB 비밀번호를 서로 다른 값으로 채운다. 실제 `.env`는 Git에 올리지 않는다.

```sh
cp deploy/.env.example deploy/.env
# deploy/.env의 DB_PASSWORD와 DB_ROOT_PASSWORD를 설정
chmod 600 deploy/.env
docker compose --env-file deploy/.env -f deploy/compose.yaml up -d --build --wait
curl --fail http://127.0.0.1:8080/actuator/health
```

MySQL이 정상 상태가 된 뒤 앱이 시작한다. 앱 시작 시 Flyway가 마이그레이션을 적용하고 Hibernate가 스키마를 검증한다. `docker compose --env-file deploy/.env -f deploy/compose.yaml ps`로 두 컨테이너의 상태를 확인할 수 있다.

## 설정과 데이터

- `APP_BIND_ADDRESS`, `APP_PORT`: 호스트에서 앱에 연결할 주소와 포트. 기본값은 `127.0.0.1:8080`이다. 외부 노출이 필요하다면 별도 접근 제어를 구성한 뒤 변경한다.
- `SESSION_COOKIE_SECURE`: 로컬 HTTP 실행은 `false`로 두고, 운영 HTTPS 연결 시 `true`로 바꾼다. 역방향 프록시를 사용하는 경우 전달 헤더 처리도 함께 설정하고 로그인·CSRF 흐름을 확인한다.
- `TOSS_SECRET_KEY`: Toss 테스트 결제를 사용할 때만 설정한다.
- MySQL 데이터는 `mysql_data` 볼륨에 남는다. 운영 데이터를 저장한 후에는 볼륨 백업과 복원 절차를 마련해야 한다. `down -v`는 볼륨을 삭제하므로 운영 환경에서 실행하지 않는다.

앱 재시작 시 메모리에 보관된 로그인 세션은 종료된다. Flyway가 적용한 스키마 변경은 앱 이미지만 이전 버전으로 되돌려 복구할 수 없다.
