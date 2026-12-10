package com.team2;

import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.DataKeySpec;
import software.amazon.awssdk.services.kms.model.DecryptRequest;
import software.amazon.awssdk.services.kms.model.DecryptResponse;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyResponse;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * 민감정보(카드번호·계좌번호) 컬럼 암호화 — 조치본 (KMS Envelope Encryption)
 *
 * v2: KMS GenerateDataKey → 데이터 키로 AES-256-GCM 암호화 → 암호화된 데이터 키와 함께 저장.
 *     CARD_ENC_KEY 환경변수 불필요. RCE 당해도 env에 키가 없음.
 *     복호화마다 KMS Decrypt API 호출 → CloudTrail 로그 남음.
 *
 * v1: 기존 CARD_ENC_KEY 환경변수 방식. 마이그레이션 기간 동안 복호화만 지원.
 *
 * 저장 형식 (v2): "v2:" + Base64( encKeyLen[2] || encKey || IV[12] || ciphertext || tag[16] )
 * 저장 형식 (v1): "v1:" + Base64( IV[12] || ciphertext || tag[16] )
 */
public final class Crypto {

    private static final String V1_PREFIX = "v1:";
    private static final String V2_PREFIX = "v2:";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String KMS_KEY_ID = "alias/team2-card-enc";
    private static final Region REGION = Region.AP_NORTHEAST_2;
    private static volatile KmsClient kms;

    private static volatile SecretKeySpec legacyKey;

    private Crypto() {}

    private static KmsClient kms() {
        if (kms == null) {
            synchronized (Crypto.class) {
                if (kms == null) {
                    kms = KmsClient.builder()
                            .region(REGION)
                            .httpClient(UrlConnectionHttpClient.builder().build())
                            .build();
                }
            }
        }
        return kms;
    }

    public static String encrypt(String plain, String aad) {
        if (plain == null) return null;
        try {
            GenerateDataKeyResponse dk = kms().generateDataKey(
                    GenerateDataKeyRequest.builder()
                            .keyId(KMS_KEY_ID)
                            .keySpec(DataKeySpec.AES_256)
                            .build());

            byte[] plaintextKey = dk.plaintext().asByteArray();
            byte[] encryptedKey = dk.ciphertextBlob().asByteArray();

            byte[] iv = new byte[IV_LEN];
            RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(plaintextKey, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));

            Arrays.fill(plaintextKey, (byte) 0);

            ByteBuffer out = ByteBuffer.allocate(2 + encryptedKey.length + IV_LEN + ct.length);
            out.putShort((short) encryptedKey.length);
            out.put(encryptedKey);
            out.put(iv);
            out.put(ct);

            return V2_PREFIX + Base64.getEncoder().encodeToString(out.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("암호화 실패", e);
        }
    }

    public static String decrypt(String stored, String aad) {
        if (stored == null) return null;

        if (stored.startsWith(V1_PREFIX)) {
            return decryptV1(stored, aad);
        }
        if (!stored.startsWith(V2_PREFIX)) {
            throw new IllegalStateException("지원하지 않는 암호문 형식");
        }

        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(V2_PREFIX.length()));
            ByteBuffer buf = ByteBuffer.wrap(all);

            short encKeyLen = buf.getShort();
            byte[] encryptedKey = new byte[encKeyLen & 0xFFFF];
            buf.get(encryptedKey);

            DecryptResponse dec = kms().decrypt(
                    DecryptRequest.builder()
                            .ciphertextBlob(SdkBytes.fromByteArray(encryptedKey))
                            .build());
            byte[] plaintextKey = dec.plaintext().asByteArray();

            byte[] iv = new byte[IV_LEN];
            buf.get(iv);
            byte[] ct = new byte[buf.remaining()];
            buf.get(ct);

            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(plaintextKey, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] pt = c.doFinal(ct);

            Arrays.fill(plaintextKey, (byte) 0);

            return new String(pt, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("복호화 실패", e);
        }
    }

    /** v1 호환 복호화 (기존 CARD_ENC_KEY 환경변수 방식, 마이그레이션용) */
    private static String decryptV1(String stored, String aad) {
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(V1_PREFIX.length()));
            if (all.length < IV_LEN + TAG_BITS / 8) throw new IllegalStateException("암호문 길이 오류");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, legacyKey(), new GCMParameterSpec(TAG_BITS, all, 0, IV_LEN));
            c.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] pt = c.doFinal(all, IV_LEN, all.length - IV_LEN);
            return new String(pt, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("v1 복호화 실패", e);
        }
    }

    private static SecretKeySpec legacyKey() {
        SecretKeySpec k = legacyKey;
        if (k != null) return k;
        synchronized (Crypto.class) {
            if (legacyKey == null) {
                String b64 = System.getenv("CARD_ENC_KEY");
                if (b64 == null || b64.trim().isEmpty()) {
                    throw new IllegalStateException("v1 암호문인데 CARD_ENC_KEY 환경변수가 없음 (마이그레이션 필요)");
                }
                byte[] raw = Base64.getDecoder().decode(b64.trim());
                legacyKey = new SecretKeySpec(raw, "AES");
            }
            return legacyKey;
        }
    }

    public static String maskCard(String last4) {
        if (last4 == null || last4.length() != 4) return "**** **** **** ****";
        return "**** **** **** " + last4;
    }
}
