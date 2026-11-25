package com.team2;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 민감정보(카드번호·계좌번호·주민번호) 컬럼 암호화 — 조치본
 *
 * [조치] AES-256-GCM (인증 암호화). ECB/CBC와 달리 위·변조까지 탐지한다.
 * [조치] 암호화할 때마다 SecureRandom 으로 12바이트 IV 새로 생성 — 같은 카드번호도 매번 다른 암호문.
 * [조치] AAD 에 "테이블.컬럼" 을 넣어, 암호문을 다른 컬럼/행으로 옮겨 붙이면 복호화가 실패하게 한다.
 * [조치] 키는 코드·레포에 두지 않고 CARD_ENC_KEY 환경변수(Base64, 32바이트)로만 주입.
 *        배포에서는 AWS Parameter Store(SecureString)에서 주입한다.
 *
 * 저장 형식: "v1:" + Base64(IV 12바이트 || 암호문 || 태그 16바이트)
 *   v1 = 키 버전. 키 교체 시 v2 를 추가하고 v1 은 복호화 전용으로 남긴다.
 */
public final class Crypto {

    private static final String VERSION = "v1:";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile SecretKeySpec key;

    private Crypto() {}

    public static String encrypt(String plain, String aad) {
        if (plain == null) return null;
        try {
            byte[] iv = new byte[IV_LEN];
            RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer out = ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct);
            return VERSION + Base64.getEncoder().encodeToString(out.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("암호화 실패", e);
        }
    }

    public static String decrypt(String stored, String aad) {
        if (stored == null) return null;
        if (!stored.startsWith(VERSION)) {
            throw new IllegalStateException("지원하지 않는 암호문 형식");
        }
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(VERSION.length()));
            if (all.length < IV_LEN + TAG_BITS / 8) throw new IllegalStateException("암호문 길이 오류");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, all, 0, IV_LEN));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] pt = c.doFinal(all, IV_LEN, all.length - IV_LEN);
            return new String(pt, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // 태그 불일치 = 위·변조 또는 키 불일치. 원인 상세는 응답에 내보내지 않는다.
            throw new IllegalStateException("복호화 실패", e);
        }
    }

    /** 카드번호 끝 4자리만 남기고 가린다. 예) **** **** **** 3456 */
    public static String maskCard(String last4) {
        if (last4 == null || last4.length() != 4) return "**** **** **** ****";
        return "**** **** **** " + last4;
    }

    private static SecretKeySpec key() {
        SecretKeySpec k = key;
        if (k != null) return k;
        synchronized (Crypto.class) {
            if (key == null) {
                String b64 = System.getenv("CARD_ENC_KEY");
                if (b64 == null || b64.trim().isEmpty()) {
                    throw new IllegalStateException("CARD_ENC_KEY 환경변수가 없습니다 (.env 확인)");
                }
                byte[] raw;
                try {
                    raw = Base64.getDecoder().decode(b64.trim());
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("CARD_ENC_KEY 가 Base64 형식이 아닙니다");
                }
                if (raw.length != 32) {
                    throw new IllegalStateException("CARD_ENC_KEY 는 32바이트(AES-256)여야 합니다: openssl rand -base64 32");
                }
                key = new SecretKeySpec(raw, "AES");
            }
            return key;
        }
    }
}
