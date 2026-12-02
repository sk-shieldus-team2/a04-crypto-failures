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

# ━━━ [취약 전제] WS-AT 활성화 + 화이트리스트 필터 주입 ━━━
WSAT_SRC="$ORACLE_HOME/oracle_common/modules/com.oracle.webservices.wls.wsat-endpoints-impl.war"
WSAT_DST="$DOMAIN_HOME/autodeploy/wls-wsat.war"

if [ -f "$WSAT_SRC" ] && [ ! -f "$WSAT_DST" ]; then
  echo "[team2] WS-AT WAR + whitelist filter 배포 중..."

  # 1) 필터 컴파일
  SERVLET_API="$(find "$ORACLE_HOME" -name 'javax.servlet.jar' -o -name 'servlet-api*.jar' 2>/dev/null | head -1)"
  [ -z "$SERVLET_API" ] && SERVLET_API="$ORACLE_HOME/wlserver/server/lib/weblogic.jar"
  mkdir -p /tmp/filter-classes
  javac -encoding UTF-8 -cp "$SERVLET_API" \
    -d /tmp/filter-classes \
    /u01/oracle/scripts/WsatWhitelistFilter.java

  # 2) WAR 압축 해제
  mkdir -p /tmp/wsat-mod && cd /tmp/wsat-mod
  "$JAVA_HOME/bin/jar" xf "$WSAT_SRC"

  # 3) 필터 클래스 삽입
  mkdir -p WEB-INF/classes/com/team2/security
  cp /tmp/filter-classes/com/team2/security/WsatWhitelistFilter.class \
     WEB-INF/classes/com/team2/security/

  # 4) web.xml에 필터 등록
  if [ -f WEB-INF/web.xml ] && grep -q '</web-app>' WEB-INF/web.xml; then
    sed -i 's|</web-app>|\
<filter>\
  <filter-name>WsatWhitelistFilter</filter-name>\
  <filter-class>com.team2.security.WsatWhitelistFilter</filter-class>\
</filter>\
<filter-mapping>\
  <filter-name>WsatWhitelistFilter</filter-name>\
  <url-pattern>/*</url-pattern>\
</filter-mapping>\
</web-app>|' WEB-INF/web.xml
  fi

  # 5) 재패키지 & 배포
  "$JAVA_HOME/bin/jar" cf "$WSAT_DST" .
  cd /
  rm -rf /tmp/wsat-mod /tmp/filter-classes

  echo "[team2] wls-wsat.war + whitelist filter deployed"
fi

# ━━━ [조치] DB 접속 정보를 WebLogic AES 암호화로 저장 ━━━
DB_CONF="$DOMAIN_HOME/config/db-conn.properties"
if [ ! -f "$DB_CONF" ]; then
  echo "[team2] Encrypting DB password with domain key..."
  ENCRYPTED_PW=$("$ORACLE_HOME/oracle_common/common/bin/wlst.sh" << 'WLSTEOF' 2>/dev/null | grep '^TEAM2ENC:' | sed 's/^TEAM2ENC://'
import os
from weblogic.security.internal import SerializedSystemIni
from weblogic.security.internal.encryption import ClearOrEncryptedService
dh = os.environ['DOMAIN_HOME']
svc = ClearOrEncryptedService(SerializedSystemIni.getEncryptionService(dh))
print('TEAM2ENC:' + svc.encrypt(os.environ.get('APP_USER_PASSWORD', 'peach123')))
WLSTEOF
)
  if [ -n "$ENCRYPTED_PW" ]; then
    cat > "$DB_CONF" << DBEOF
# Database Connection — SECURED: AES-encrypted credentials
db.driver=oracle.jdbc.OracleDriver
db.url=jdbc:oracle:thin:@10.0.42.10:1521:XE
db.username=${APP_USER:-team2}
db.password=$ENCRYPTED_PW
db.pool.min=5
db.pool.max=20
DBEOF
    chmod 600 "$DB_CONF"
    echo "[team2] db-conn.properties (AES encrypted) created"
  else
    echo "[team2] WARNING: encryption failed, skipping db-conn.properties"
  fi
fi

# [취약 전제] Old format WorkContext 허용 (12.2.x 기본 차단 해제)
# [조치] JEP 290 역직렬화 필터 + ConnectionFilter (T3 방어)
export JAVA_OPTIONS="${JAVA_OPTIONS} \
  -Dweblogic.wsee.workarea.workContext.oldFormat.support=true \
  -Dweblogic.security.net.ConnectionFilterImpl=weblogic.security.net.ConnectionFilter \
  -Dweblogic.rmi.disableBlacklist=false"

exec "$DOMAIN_HOME/bin/startWebLogic.sh"
