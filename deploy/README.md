# 배포 문서

- Docker 앱 CI/CD: [CI-CD.md](CI-CD.md)
- 운영 Prometheus·Grafana: [monitoring/README.md](monitoring/README.md)
- 정적 웹 배포: 아래 절차

## 정적 웹 배포

`deploy/web`은 `matstar.kr`의 정적 정책 페이지와 초대 링크 랜딩 페이지를 제공한다.

## 배포

EC2에서 저장소를 최신 `main`으로 갱신한 뒤 다음을 실행한다.

```bash
cd ~/matstar
sudo install -d -m 755 /var/www/matstar/.well-known
sudo rsync -a deploy/web/ /var/www/matstar/
sudo install -m 644 deploy/nginx/matstar-web.conf /etc/nginx/sites-available/matstar-web
sudo nginx -t
sudo systemctl reload nginx
```

기존 `matstar-web` Nginx 사이트 설정을 이 저장소 파일로 관리한다. 인증서 갱신은 Certbot이 기존 인증서 경로를 그대로 사용한다.

## App Store 출시 후

`deploy/web/invite/index.html`의 `data-app-store-url`에 실제 App Store URL을 넣는다.

```html
<a class="store-link" data-app-store-url="https://apps.apple.com/app/id앱ID">
```

## 확인

```bash
curl -i https://matstar.kr/.well-known/apple-app-site-association
curl -I https://matstar.kr/invite/test-token
curl -I https://matstar.kr/privacy/
curl -I https://matstar.kr/terms/
```

- AASA 요청은 `200 OK`, `Content-Type: application/json`이어야 한다.
- 초대 링크 요청은 `200 OK`와 랜딩 페이지를 반환해야 한다.
- 개인정보 처리방침과 이용약관의 시행일 및 Apple 로그인 문구가 새 페이지와 일치해야 한다.
