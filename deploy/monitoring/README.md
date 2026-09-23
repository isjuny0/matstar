# 운영 모니터링

앱이 배포된 EC2에서 Prometheus가 Spring Boot와 PostgreSQL exporter를 15초마다 수집하고, Grafana의 `Matstar 운영 개요` 대시보드에 표시한다. 모니터링 서비스는 앱 배포와 별도 Compose 프로젝트로 실행한다. 앱 관리 포트 `9090`은 Docker 네트워크 안에서만 열리고, Prometheus와 Grafana 웹 화면은 호스트의 `127.0.0.1:19090`, `127.0.0.1:3000`에만 바인딩된다.

## 처음 설치

1. `free -h`와 `df -h /`로 서버 자원을 확인한다. 앱·PostgreSQL과 함께 운영할 때는 물리 메모리를 최소 2GiB로 확보한다. 1GiB 서버에서 이미 스왑을 사용하고 있다면 모니터링 컨테이너를 시작하기 전에 서버 크기를 늘린다. 디스크 여유도 Prometheus 보관 한도(1GB)와 컨테이너 이미지 크기를 고려해 확인한다.
2. 이 변경이 포함된 앱 이미지를 배포하고 `docker compose -f docker-compose.prod.yml ps`에서 앱과 DB가 정상인지 확인한다. 모니터링 Compose는 앱 Compose가 만든 `matstar_default` 네트워크에 연결되므로 앱을 먼저 실행해야 한다.
3. EC2의 `deploy/monitoring/.env`를 만들고 강한 임의 문자열로 `MONITORING_DB_PASSWORD`와 `GRAFANA_ADMIN_PASSWORD`를 설정한다. `chmod 600 deploy/monitoring/.env`로 접근을 제한하고 Git에 올리지 않는다. 앱의 기존 루트 `.env`는 그대로 둔다. `bash deploy/monitoring/compose.sh config --quiet`로 필수 값이 있는지 확인한다.
4. `bash deploy/monitoring/setup-db-user.sh`를 실행한다. 이 스크립트는 PostgreSQL에 `matstar_monitor` 전용 로그인 계정을 만들거나 비밀번호를 갱신하고, 통계 조회용 `pg_monitor` 권한을 부여한다.
5. `bash deploy/monitoring/compose.sh up -d`로 수집기를 시작한다.

Prometheus 데이터는 7일 또는 1GB 중 먼저 도달한 한도까지 보관한다. Grafana 설정과 대시보드 변경분은 버전 관리하고, Grafana 사용자 정보·Prometheus 시계열은 Docker 볼륨에 남는다.

## 확인

```bash
bash deploy/monitoring/compose.sh ps
curl -fsS http://127.0.0.1:3000/api/health
curl -fsS 'http://127.0.0.1:19090/api/v1/query?query=up'
curl -fsS 'http://127.0.0.1:19090/api/v1/query?query=pg_up'
```

Prometheus의 `Status → Targets`에서 `matstar-app`과 `postgres`가 `UP`이어야 한다. Grafana의 `Matstar 운영 개요`에는 HTTP 요청 수·p95·5xx 비율, Hikari 연결 풀, JVM 힙, PostgreSQL 연결·커밋 수가 보인다. 배포 직후 요청이 아직 없으면 HTTP 지연·오류율 그래프는 비어 있을 수 있다. PostgreSQL exporter의 `pg_up=0`이면 전용 계정 비밀번호와 DB 연결을 점검한다. 앱 대상이 `DOWN`이면 새 앱 이미지가 배포됐는지와 관리 포트 `9090` 설정을 확인한다.

Grafana에 로컬 컴퓨터에서 접속하려면 AWS CLI와 Session Manager 플러그인으로 포트 포워딩 세션을 연다. EC2 인스턴스 ID는 GitHub `production` 환경의 `EC2_INSTANCE_ID` 값이다.

```bash
aws ssm start-session --target "$EC2_INSTANCE_ID" \
  --document-name AWS-StartPortForwardingSession \
  --parameters '{"portNumber":["3000"],"localPortNumber":["3000"]}'
```

세션이 열린 동안 브라우저에서 `http://127.0.0.1:3000`에 접속하고 Grafana 관리자 계정 `admin`과 EC2 `.env`의 비밀번호로 로그인한다. Prometheus 화면이 필요하면 같은 방식으로 원격 포트 `19090`을 전달한다. EC2 보안 그룹에 3000·19090·9090 포트를 열 필요는 없다.

## 운영과 제한

`bash deploy/monitoring/compose.sh logs --tail=100 prometheus postgres-exporter grafana`로 장애 로그를 본다. 모니터링 설정을 바꿨다면 `bash deploy/monitoring/compose.sh up -d --force-recreate`로 적용한다. 중지할 때는 `bash deploy/monitoring/compose.sh down`을 사용한다. `down -v`는 저장된 시계열과 Grafana 사용자 데이터를 삭제하므로 초기화할 때만 쓴다. 앱 재배포 시 모니터링 Compose를 다시 시작할 필요는 없다. Grafana 관리자 비밀번호는 최초 실행 때 저장되므로 이후 `.env` 값만 바꿔서는 비밀번호가 변경되지 않는다.

현재 구성은 앱·DB의 지표 수집과 시각화까지 담당한다. 알림 수신처와 장애 대응 기준은 아직 정하지 않았으므로 자동 알림은 설정하지 않았다. Prometheus는 같은 EC2에 있으므로 EC2 자체가 중단되면 대시보드도 접근할 수 없다. 서버 장애 감지는 별도 외부 관측 지점이 필요하다. Grafana는 단일 인스턴스의 SQLite 저장소를 사용하므로 다중 인스턴스나 고가용성이 필요해지면 별도 DB로 이전해야 한다.
