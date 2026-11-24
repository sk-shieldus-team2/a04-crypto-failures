# nginx on Ubuntu 22.04 — 조치본
FROM ubuntu:22.04

ENV DEBIAN_FRONTEND=noninteractive

RUN apt-get update \
 && apt-get install -y --no-install-recommends nginx \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /etc/nginx/sites-enabled/default \
 && ln -sf /dev/stdout /var/log/nginx/access.log \
 && ln -sf /dev/stderr /var/log/nginx/error.log

COPY fixed/team2.conf /etc/nginx/sites-enabled/team2.conf

# [조치] T3 stream 프록시 제거 — CVE-2020-2555 T3 경로 무력화
# 취약본에 있던 stream { listen 7001; proxy_pass weblogic:7001; } 블록을 삭제

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
