# nginx on Ubuntu 22.04 (EC2 Ubuntu에 apt로 설치하는 것과 같은 방식)
FROM ubuntu:22.04

ENV DEBIAN_FRONTEND=noninteractive

RUN apt-get update \
 && apt-get install -y --no-install-recommends nginx libnginx-mod-stream \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /etc/nginx/sites-enabled/default \
 && ln -sf /dev/stdout /var/log/nginx/access.log \
 && ln -sf /dev/stderr /var/log/nginx/error.log

COPY vuln/team2.conf /etc/nginx/sites-enabled/team2.conf
COPY vuln/frontend/dist /var/www/html

# T3/IIOP도 WAS로 중계 (관리·모니터링용으로 열어둔 구성 — 취약점 공격면)
RUN printf '\nstream {\n    server {\n        listen 7001;\n        proxy_pass weblogic:7001;\n    }\n}\n' >> /etc/nginx/nginx.conf

EXPOSE 80 7001
CMD ["nginx", "-g", "daemon off;"]
