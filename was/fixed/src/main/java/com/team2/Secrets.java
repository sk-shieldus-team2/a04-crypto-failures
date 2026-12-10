package com.team2;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;

/**
 * SSM Parameter Store SecureString 조회.
 * EC2 IAM Role(diaglab-role-server)로 인증, KMS(alias/team2-card-enc)로 복호화.
 * SSM 접근 불가 시(로컬 Docker 등) 환경변수 폴백.
 */
public final class Secrets {

    private static final Region REGION = Region.AP_NORTHEAST_2;
    private static volatile SsmClient ssm;

    private static volatile String dbPassword;
    private static volatile String jwtSecret;

    private Secrets() {}

    private static SsmClient ssm() {
        if (ssm == null) {
            synchronized (Secrets.class) {
                if (ssm == null) {
                    ssm = SsmClient.builder()
                            .region(REGION)
                            .httpClient(UrlConnectionHttpClient.builder().build())
                            .build();
                }
            }
        }
        return ssm;
    }

    public static String dbPassword() {
        if (dbPassword == null) {
            synchronized (Secrets.class) {
                if (dbPassword == null) {
                    dbPassword = fetchParam("/team2/APP_USER_PASSWORD", "APP_USER_PASSWORD");
                }
            }
        }
        return dbPassword;
    }

    public static String jwtSecret() {
        if (jwtSecret == null) {
            synchronized (Secrets.class) {
                if (jwtSecret == null) {
                    jwtSecret = fetchParam("/team2/JWT_SECRET", "JWT_SECRET");
                }
            }
        }
        return jwtSecret;
    }

    private static String fetchParam(String ssmName, String envFallback) {
        try {
            return ssm().getParameter(
                    GetParameterRequest.builder()
                            .name(ssmName)
                            .withDecryption(true)
                            .build()
            ).parameter().value();
        } catch (Exception e) {
            String env = System.getenv(envFallback);
            if (env != null && !env.isEmpty()) return env;
            throw new IllegalStateException(
                    "SSM " + ssmName + " 조회 실패, 환경변수 " + envFallback + "도 없음", e);
        }
    }
}
