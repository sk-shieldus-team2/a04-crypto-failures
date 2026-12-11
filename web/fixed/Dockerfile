# 조치본 nginx — PQC TLS (X25519MLKEM768) + WS-AT/T3 차단
FROM nginx:alpine

# 자체서명 인증서 생성 (데모용)
RUN apk add --no-cache openssl \
    && mkdir -p /etc/nginx/ssl \
    && openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 \
        -keyout /etc/nginx/ssl/server.key -out /etc/nginx/ssl/server.crt \
        -days 365 -nodes -subj "/CN=team2-fixed.local"

COPY fixed/team2.conf /etc/nginx/conf.d/default.conf
COPY fixed/classic-tls.conf /etc/nginx/conf.d/classic-tls.conf

# [조치] T3 stream 프록시 없음 — CVE-2020-2555 T3 경로 무력화
EXPOSE 80 443 9443
