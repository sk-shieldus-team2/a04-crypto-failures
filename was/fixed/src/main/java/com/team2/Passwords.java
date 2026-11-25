package com.team2;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 비밀번호 해시 — 조치본
 *
 * [조치] 평문 저장 → PBKDF2-HMAC-SHA256 (JDK8 기본 제공, 외부 라이브러리 불필요)
 * [조치] 사용자마다 16바이트 랜덤 솔트 → 같은 비밀번호도 해시가 다름, 레인보우 테이블 무력화
 * [조치] 반복 600,000회 (OWASP Password Storage Cheat Sheet 권고) → 오프라인 대입 비용 증가
 * [조치] 비교는 MessageDigest.isEqual (상수 시간) → 타이밍 공격 방지
 *
 * 저장 형식: pbkdf2_sha256$반복횟수$Base64(솔트)$Base64(해시)
 *   반복횟수를 해시에 같이 저장하므로, 나중에 올려도 기존 해시는 그대로 검증된다.
 */
public final class Passwords {

    private static final String ALG = "PBKDF2WithHmacSHA256";
    private static final String PREFIX = "pbkdf2_sha256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_LEN = 16;
    private static final int HASH_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 존재하지 않는 아이디로 로그인할 때도 같은 시간이 걸리게 하는 더미 해시 */
    private static final String DUMMY = hash("dummy-password-for-timing");

    private Passwords() {}

    public static String hash(String password) {
        byte[] salt = new byte[SALT_LEN];
        RANDOM.nextBytes(salt);
        byte[] dk = pbkdf2(password.toCharArray(), salt, ITERATIONS);
        Base64.Encoder b64 = Base64.getEncoder();
        return PREFIX + "$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(dk);
    }

    public static boolean verify(String password, String stored) {
        if (password == null) return false;
        if (stored == null) {
            verify(password, DUMMY);   // 아이디 없음도 같은 비용을 치르게 한다
            return false;
        }
        String[] p = stored.split("\\$");
        if (p.length != 4 || !PREFIX.equals(p[0])) return false;
        try {
            int iter = Integer.parseInt(p[1]);
            byte[] salt = Base64.getDecoder().decode(p[2]);
            byte[] expected = Base64.getDecoder().decode(p[3]);
            byte[] actual = pbkdf2(password.toCharArray(), salt, iter);
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] pw, byte[] salt, int iter) {
        PBEKeySpec spec = new PBEKeySpec(pw, salt, iter, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance(ALG).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 사용 불가", e);
        } finally {
            spec.clearPassword();
        }
    }
}
