package com.proof.global.file.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class FileCipherTest {

    // 테스트 전용 키 (실제 서버 키 아님)
    static final String KEY_1 = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    static final String KEY_2 = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    /** 파이썬 tests/test_file_crypto.py와 같은 값 — 파이썬이 만든 암호문을 Java가 푸는지 확인한다. */
    static final String PYTHON_VECTOR =
            "UFJGRQEBAAECAwQFBgcICQoLLeS5f90d1Kug1Xu1fcLfC/YZEZQoqWKcOMWhr6Q4sps3oRaID63Kfn3rteAzyh8AoKGio6SlpqeoqaqrC4z4xuZj7yvmRWtGk5dYZp01zTB4AtKALKYGa+Y+mZxqVhet4G0VU6hF/n8dgEnNWXYvGra0Tg==";
    static final String VECTOR_PLAIN = "프루프 암호화 교차 확인 PROOF";

    private final FileCipher cipher = new FileCipher("1:" + KEY_1, 1);

    @Test
    void 암호화한_내용을_다시_풀면_원본과_같다() {
        byte[] plain = "이력서 PDF 내용".getBytes(StandardCharsets.UTF_8);

        byte[] encrypted = cipher.encrypt(plain);

        assertThat(FileCipher.isEncrypted(encrypted)).isTrue();
        assertThat(encrypted).hasSize(plain.length + FileCipher.OVERHEAD);
        assertThat(new String(encrypted, StandardCharsets.ISO_8859_1)).doesNotContain("PDF");
        assertThat(cipher.decrypt(encrypted)).isEqualTo(plain);
    }

    @Test
    void 빈_파일과_큰_파일도_처리한다() {
        byte[] large = new byte[10 * 1024 * 1024];
        large[large.length - 1] = 7;

        assertThat(cipher.decrypt(cipher.encrypt(new byte[0]))).isEmpty();
        assertThat(cipher.decrypt(cipher.encrypt(large))).isEqualTo(large);
    }

    @Test
    void 같은_파일도_암호화할_때마다_결과가_다르다() {
        byte[] plain = "같은 내용".getBytes(StandardCharsets.UTF_8);

        assertThat(cipher.encrypt(plain)).isNotEqualTo(cipher.encrypt(plain));
    }

    @Test
    void 표시가_없는_기존_평문_파일은_그대로_돌려준다() {
        byte[] legacy = "%PDF-1.7 기존 파일".getBytes(StandardCharsets.UTF_8);

        assertThat(cipher.decrypt(legacy)).isSameAs(legacy);
    }

    @Test
    void 한_바이트라도_바뀌면_복호화에_실패한다() {
        byte[] encrypted = cipher.encrypt("원본".getBytes(StandardCharsets.UTF_8));

        for (int index : new int[] {5, 10, 70, encrypted.length - 1}) {
            byte[] tampered = encrypted.clone();
            tampered[index] ^= 1;
            assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void 다른_키로는_풀_수_없다() {
        byte[] encrypted = cipher.encrypt("원본".getBytes(StandardCharsets.UTF_8));
        FileCipher other = new FileCipher("1:" + KEY_2, 1);

        assertThatThrownBy(() -> other.decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("복호화 실패");
    }

    @Test
    void 키를_교체해도_옛_키로_저장한_파일을_읽는다() {
        byte[] old = cipher.encrypt("옛 파일".getBytes(StandardCharsets.UTF_8));
        FileCipher rotated = new FileCipher("1:" + KEY_1 + ",2:" + KEY_2, 2);

        byte[] fresh = rotated.encrypt("새 파일".getBytes(StandardCharsets.UTF_8));

        assertThat(fresh[5]).isEqualTo((byte) 2);
        assertThat(new String(rotated.decrypt(old), StandardCharsets.UTF_8)).isEqualTo("옛 파일");
        assertThat(new String(rotated.decrypt(fresh), StandardCharsets.UTF_8)).isEqualTo("새 파일");
    }

    @Test
    void 키_번호가_없으면_알려준다() {
        byte[] encrypted = new FileCipher("2:" + KEY_2, 2).encrypt(new byte[] {1});

        assertThatThrownBy(() -> cipher.decrypt(encrypted)).hasMessageContaining("2번 파일 암호화 키가 없어");
    }

    @Test
    void 키가_없으면_암호화하지_않는다() {
        FileCipher disabled = new FileCipher("", 1);
        byte[] plain = {1, 2, 3};

        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.encrypt(plain)).isSameAs(plain);
    }

    @Test
    void 잘못된_키_설정은_서버_시작에서_막는다() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new FileCipher("1:" + shortKey, 1)).hasMessageContaining("32바이트");
        assertThatThrownBy(() -> new FileCipher("abc", 1)).hasMessageContaining("형식");
        assertThatThrownBy(() -> new FileCipher("1:" + KEY_1, 2)).hasMessageContaining("2 번 키가");
        assertThatThrownBy(() -> new FileCipher("1:" + KEY_1 + ",1:" + KEY_2, 1)).hasMessageContaining("두 번");
    }

    @Test
    void 파이썬이_암호화한_파일을_푼다() {
        byte[] fromPython = Base64.getDecoder().decode(PYTHON_VECTOR);

        assertThat(new String(cipher.decrypt(fromPython), StandardCharsets.UTF_8)).isEqualTo(VECTOR_PLAIN);
    }
}
