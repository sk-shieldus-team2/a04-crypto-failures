#!/bin/bash
set -e

PROPS=/u01/oracle/properties/domain.properties

# 도메인이 없을 때만 생성 (컨테이너를 새로 만들면 다시 생성됨)
if [ ! -f "$DOMAIN_HOME/config/config.xml" ]; then
  # 관리자 계정을 환경변수에서 받아 도메인 생성용 properties 파일을 만든다.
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

  # 기동 시 관리자 계정을 묻지 않도록 boot.properties 작성 (첫 기동 때 WebLogic이 암호화함)
  mkdir -p "$DOMAIN_HOME/servers/AdminServer/security"
  grep -E '^(username|password)=' "$PROPS" > "$DOMAIN_HOME/servers/AdminServer/security/boot.properties"

  # 평문 비밀번호 흔적 제거 (도메인 생성 후에는 필요 없음)
  rm -f "$PROPS"
fi

# CVE-2017-10271: WS-AT WAR를 autodeploy에 복사 (HTTP XMLDecoder RCE 경로)
WSAT_SRC="$ORACLE_HOME/oracle_common/modules/com.oracle.webservices.wls.wsat-endpoints-impl.war"
WSAT_DST="$DOMAIN_HOME/autodeploy/wls-wsat.war"
if [ -f "$WSAT_SRC" ] && [ ! -f "$WSAT_DST" ]; then
  cp "$WSAT_SRC" "$WSAT_DST"
  echo "[team2] wls-wsat.war deployed to autodeploy"
fi

# ━━━ [취약] DB 접속 정보를 평문으로 저장 ━━━
DB_CONF="$DOMAIN_HOME/config/db-conn.properties"
if [ ! -f "$DB_CONF" ]; then
  cat > "$DB_CONF" << DBEOF
# Database Connection — VULNERABLE: plaintext credentials
db.driver=oracle.jdbc.OracleDriver
db.url=jdbc:oracle:thin:@10.0.42.10:1521:XE
db.username=${APP_USER:-team2}
db.password=${APP_USER_PASSWORD:-peach123}
db.pool.min=5
db.pool.max=20
DBEOF
  echo "[team2] db-conn.properties (plaintext) created"
fi

# CVE-2017-10271: Old format WorkContext 허용 (12.2.x 기본 차단 해제)
# T3 역직렬화 블랙리스트 비활성화 (취약 환경 재현)
export JAVA_OPTIONS="${JAVA_OPTIONS} \
  -Dweblogic.wsee.workarea.workContext.oldFormat.support=true \
  -Dweblogic.rmi.disableBlacklist=true"

exec "$DOMAIN_HOME/bin/startWebLogic.sh"
