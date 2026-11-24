# -*- coding: utf-8 -*-
# WLST(offline) 도메인 생성 스크립트 — 조치본
import os

props = {}
for line in open('/u01/oracle/properties/domain.properties'):
    line = line.strip()
    if line and not line.startswith('#') and '=' in line:
        k, v = line.split('=', 1)
        props[k.strip()] = v.strip()

oracle_home = os.environ['ORACLE_HOME']
if os.path.basename(oracle_home) == 'oracle_common':
    oracle_home = os.path.dirname(oracle_home)
domain_home = os.environ['DOMAIN_HOME']

readTemplate(oracle_home + '/wlserver/common/templates/wls/wls.jar')

cd('/Security/base_domain/User/weblogic')
cmo.setName(props['username'])
cmo.setPassword(props['password'])

cd('/Servers/AdminServer')
set('ListenAddress', '')
set('ListenPort', int(os.environ.get('WLS_PORT', '7001')))

# Oracle 데이터소스
ds = 'team2DS'
cd('/')
create(ds, 'JDBCSystemResource')
cd('/JDBCSystemResource/' + ds + '/JdbcResource/' + ds)
create('dsParams', 'JDBCDataSourceParams')
cd('JDBCDataSourceParams/NO_NAME_0')
set('JNDIName', 'jdbc/' + ds)
set('GlobalTransactionsProtocol', 'None')

cd('/JDBCSystemResource/' + ds + '/JdbcResource/' + ds)
create('drvParams', 'JDBCDriverParams')
cd('JDBCDriverParams/NO_NAME_0')
set('DriverName', 'oracle.jdbc.OracleDriver')
set('URL', os.environ['DB_URL'])
set('PasswordEncrypted', os.environ['APP_USER_PASSWORD'])
create('dsProps', 'Properties')
cd('Properties/NO_NAME_0')
create('user', 'Property')
cd('Property/user')
cmo.setValue(os.environ['APP_USER'])

cd('/JDBCSystemResource/' + ds + '/JdbcResource/' + ds)
create('poolParams', 'JDBCConnectionPoolParams')
cd('JDBCConnectionPoolParams/NO_NAME_0')
set('TestTableName', 'SQL SELECT 1 FROM DUAL')
set('InitialCapacity', 0)

assign('JDBCSystemResource', ds, 'Target', 'AdminServer')

# [조치] WebLogic 연결 필터 — T3 접속을 내부 IP만 허용
cd('/')
cd('/SecurityConfiguration/base_domain')
set('ConnectionLoggerEnabled', 'true')
set('ConnectionFilter', 'weblogic.security.net.ConnectionFilterImpl')
# was 자신(127.0.0.1) + web-s2(10.0.22.134)만 허용, 나머지 T3 차단
set('ConnectionFilterRules', [
    '10.0.22.134 * * allow',
    '127.0.0.1 * * allow',
    '10.0.32.10 * * allow',
    '0.0.0.0/0 * 7001 deny t3 t3s',
])

setOption('ServerStartMode', 'dev')
setOption('OverwriteDomain', 'true')
writeDomain(domain_home)
closeTemplate()
exit()
