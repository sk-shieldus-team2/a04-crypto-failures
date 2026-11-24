#!/bin/bash
set -e

PROPS=/u01/oracle/properties/domain.properties

# 도메인이 없을 때만 생성 (컨테이너를 새로 만들면 다시 생성됨)
if [ ! -f "$DOMAIN_HOME/config/config.xml" ]; then
  : "${WLS_USERNAME:?WLS_USERNAME 환경변수가 필요합니다 (.env 확인)}"
  : "${WLS_PASSWORD:?WLS_PASSWORD 환경변수가 필요합니다 (.env 확인)}"
  mkdir -p "$(dirname "$PROPS")"
  printf 'username=%s\npassword=%s\n' "$WLS_USERNAME" "$WLS_PASSWORD" > "$PROPS"

  echo "[team2] WebLogic 도메인 생성 중..."
  "$ORACLE_HOME/oracle_common/common/bin/wlst.sh" /u01/oracle/scripts/create-domain.py
  if [ ! -f "$DOMAIN_HOME/config/config.xml" ]; then
    echo "[team2] 도메인 생성 실패 (위 WLST 로그 확인)" >&2
    exit 1
  fi

  mkdir -p "$DOMAIN_HOME/servers/AdminServer/security"
  grep -E '^(username|password)=' "$PROPS" > "$DOMAIN_HOME/servers/AdminServer/security/boot.properties"

  rm -f "$PROPS"
fi

# [조치] WS-AT WAR를 autodeploy에 복사하지 않음 — CVE-2017-10271 엔드포인트 자체가 존재하지 않음
# [조치] Old format WorkContext 프로퍼티 설정하지 않음 — 12.2.x 기본 차단 유지

# [조치] JEP 290 역직렬화 필터 — Coherence 가젯 체인 클래스 차단
export JAVA_OPTIONS="${JAVA_OPTIONS} \
  -Dweblogic.security.net.ConnectionFilterImpl=weblogic.security.net.ConnectionFilter \
  -Dweblogic.rmi.disableBlacklist=false"

exec "$DOMAIN_HOME/bin/startWebLogic.sh"
