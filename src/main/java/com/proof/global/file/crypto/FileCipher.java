package com.proof.global.file.crypto;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 업로드 파일을 AES-256-GCM 봉투 암호화로 암호화 · 복호화한다.
 *
 * <p>파일마다 무작위 데이터 키(DEK)로 내용을 암호화하고, DEK는 마스터 키(KEK)로 감싸 파일 앞에 함께 저장한다.
 * 형식: "PRFE"(4) | 형식 버전(1) | 키 번호(1) | 감싼 DEK = IV(12) + 암호문(32) + 태그(16) | 파일 IV(12) | 암호문 + 태그(16).
 * 앞 6바이트는 AAD로 넣어 키 번호를 바꿔치기하면 복호화가 실패한다.
 * 파이썬 core/file_crypto.py가 같은 형식을 읽는다.
 */
@Component
public class FileCipher {

    private static final Logger log = LoggerFactory.getLogger(FileCipher.class);

    static final byte[] MAGIC = {'P', 'R', 'F', 'E'};
    static final byte FORMAT_VERSION = 1;
    private static final int PREFIX_LENGTH = 6;        // 표시 4 + 버전 1 + 키 번호 1
    private static final int KEY_LENGTH = 32;          // AES-256
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_LENGTH = TAG_BITS / 8;
    private static final int WRAPPED_KEY_LENGTH = IV_LENGTH + KEY_LENGTH + TAG_LENGTH;   // 60
    private static final int HEADER_LENGTH = PREFIX_LENGTH + WRAPPED_KEY_LENGTH + IV_LENGTH;
    /** 암호화로 늘어나는 바이트 수 (헤더 + 본문 태그) */
    public static final int OVERHEAD = HEADER_LENGTH + TAG_LENGTH;   // 94

    private final SecureRandom random = new SecureRandom();
    private final Map<Integer, SecretKey> keys;
    private final int activeKeyId;

    /**
     * @param keys      "번호:base64 32바이트" 목록, 쉼표로 구분 (예: 1:abc...=,2:def...=). 비면 암호화하지 않는다.
     * @param activeKey 새로 저장할 때 쓸 키 번호
     */
    public FileCipher(
            @Value("${file.encryption.keys:}") String keys,
            @Value("${file.encryption.active-key:1}") int activeKey) {
        this.keys = parseKeys(keys);
        this.activeKeyId = activeKey;

        if (this.keys.isEmpty()) {
            log.warn("FILE_ENCRYPTION_KEYS가 비어 있어 업로드 파일을 암호화하지 않고 저장합니다 (로컬 개발용).");
        } else if (!this.keys.containsKey(activeKey)) {
            throw new IllegalStateException("FILE_ENCRYPTION_ACTIVE_KEY=" + activeKey + " 번 키가 FILE_ENCRYPTION_KEYS에 없습니다.");
        }
    }

    /** 키가 설정돼 있어 새 파일을 암호화하는지 */
    public boolean enabled() {
        return !keys.isEmpty();
    }

    /** 앞부분이 암호화 표시(PRFE)로 시작하는지 */
    public static boolean isEncrypted(byte[] data) {
        return data.length >= MAGIC.length && Arrays.equals(data, 0, MAGIC.length, MAGIC, 0, MAGIC.length);
    }

    /** 평문을 암호화한다. 키가 없으면 평문을 그대로 돌려준다. */
    public byte[] encrypt(byte[] plain) {
        if (!enabled()) {
            return plain;
        }

        byte[] prefix = {MAGIC[0], MAGIC[1], MAGIC[2], MAGIC[3], FORMAT_VERSION, (byte) activeKeyId};
        byte[] dek = randomBytes(KEY_LENGTH);
        try {
            // 1. 파일 내용은 이 파일만의 DEK로 암호화
            byte[] fileIv = randomBytes(IV_LENGTH);
            byte[] body = gcm(Cipher.ENCRYPT_MODE, new SecretKeySpec(dek, "AES"), fileIv, prefix, plain);

            // 2. DEK는 마스터 키로 감싼다
            byte[] keyIv = randomBytes(IV_LENGTH);
            byte[] wrappedDek = gcm(Cipher.ENCRYPT_MODE, keys.get(activeKeyId), keyIv, prefix, dek);

            return ByteBuffer.allocate(HEADER_LENGTH + body.length)
                    .put(prefix).put(keyIv).put(wrappedDek).put(fileIv).put(body)
                    .array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("파일 암호화 실패", e);
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    /** 암호화된 파일이면 복호화하고, 표시가 없는 기존 평문 파일이면 그대로 돌려준다. */
    public byte[] decrypt(byte[] data) {
        if (!isEncrypted(data)) {
            return data;
        }
        if (data.length < OVERHEAD) {
            throw new IllegalStateException("암호화된 파일이 손상됐습니다 (길이 부족).");
        }
        if (data[4] != FORMAT_VERSION) {
            throw new IllegalStateException("지원하지 않는 암호화 형식 버전입니다: " + data[4]);
        }

        int keyId = Byte.toUnsignedInt(data[5]);
        SecretKey kek = keys.get(keyId);
        if (kek == null) {
            throw new IllegalStateException(keyId + "번 파일 암호화 키가 없어 파일을 열 수 없습니다.");
        }

        byte[] prefix = Arrays.copyOfRange(data, 0, PREFIX_LENGTH);
        int pos = PREFIX_LENGTH;
        byte[] keyIv = Arrays.copyOfRange(data, pos, pos += IV_LENGTH);
        byte[] wrappedDek = Arrays.copyOfRange(data, pos, pos += KEY_LENGTH + TAG_LENGTH);
        byte[] fileIv = Arrays.copyOfRange(data, pos, pos += IV_LENGTH);

        byte[] dek = null;
        try {
            dek = gcm(Cipher.DECRYPT_MODE, kek, keyIv, prefix, wrappedDek);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(dek, "AES"), new GCMParameterSpec(TAG_BITS, fileIv));
            cipher.updateAAD(prefix);
            return cipher.doFinal(data, pos, data.length - pos);
        } catch (GeneralSecurityException e) {
            // 태그가 맞지 않음 = 파일이 바뀌었거나 키가 다름
            throw new IllegalStateException("파일 복호화 실패 (파일 변조 또는 키 불일치)", e);
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
        }
    }

    private static byte[] gcm(int mode, SecretKey key, byte[] iv, byte[] aad, byte[] input)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(aad);
        return cipher.doFinal(input);
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private static Map<Integer, SecretKey> parseKeys(String value) {
        Map<Integer, SecretKey> result = new LinkedHashMap<>();
        if (!StringUtils.hasText(value)) {
            return Collections.unmodifiableMap(result);
        }

        for (String entry : value.split(",")) {
            String trimmed = entry.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            int colon = trimmed.indexOf(':');
            if (colon <= 0) {
                throw new IllegalStateException("FILE_ENCRYPTION_KEYS 형식은 '번호:base64키'입니다.");
            }

            int id;
            try {
                id = Integer.parseInt(trimmed.substring(0, colon));
            } catch (NumberFormatException e) {
                throw new IllegalStateException("FILE_ENCRYPTION_KEYS의 키 번호는 1~255 숫자여야 합니다.");
            }
            if (id < 1 || id > 255) {
                throw new IllegalStateException("FILE_ENCRYPTION_KEYS의 키 번호는 1~255 숫자여야 합니다.");
            }

            byte[] raw;
            try {
                raw = Base64.getDecoder().decode(trimmed.substring(colon + 1));
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(id + "번 파일 암호화 키가 base64가 아닙니다.");
            }
            if (raw.length != KEY_LENGTH) {
                // 키 값은 로그에 남기지 않는다
                throw new IllegalStateException(id + "번 파일 암호화 키는 32바이트여야 합니다 (openssl rand -base64 32).");
            }
            if (result.put(id, new SecretKeySpec(raw, "AES")) != null) {
                throw new IllegalStateException("FILE_ENCRYPTION_KEYS에 " + id + "번 키가 두 번 있습니다.");
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
