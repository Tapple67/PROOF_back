package com.proof.global.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.proof.global.file.crypto.FileCipher;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockMultipartFile;

class EncryptingFileStorageTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @TempDir
    Path uploadDir;

    private EncryptingFileStorage storage() {
        return new EncryptingFileStorage(new LocalFileStorage(uploadDir.toString()), new FileCipher("1:" + KEY, 1));
    }

    @Test
    void 디스크에는_암호문만_남고_읽으면_원본이다() throws Exception {
        byte[] pdf = "%PDF-1.7 이력서 내용".getBytes(StandardCharsets.UTF_8);
        EncryptingFileStorage storage = storage();

        String key = storage.save(new MockMultipartFile("file", "resume.PDF", "application/pdf", pdf), "documents");

        assertThat(key).startsWith("documents/").endsWith(".pdf");
        byte[] onDisk = Files.readAllBytes(uploadDir.resolve(key));
        assertThat(FileCipher.isEncrypted(onDisk)).isTrue();
        assertThat(new String(onDisk, StandardCharsets.ISO_8859_1)).doesNotContain("%PDF");
        assertThat(storage.read(key).getContentAsByteArray()).isEqualTo(pdf);
        assertThat(storage.locate(key)).isEqualTo(uploadDir.resolve(key).toAbsolutePath().normalize().toString());
    }

    @Test
    void README도_암호화해_저장한다() throws Exception {
        EncryptingFileStorage storage = storage();

        String key = storage.saveText("# 프로젝트 README", "documents");

        assertThat(key).endsWith(".md");
        assertThat(FileCipher.isEncrypted(Files.readAllBytes(uploadDir.resolve(key)))).isTrue();
        assertThat(storage.read(key).getContentAsString(StandardCharsets.UTF_8)).isEqualTo("# 프로젝트 README");
    }

    @Test
    void 암호화_전에_저장된_평문_파일도_읽는다() throws Exception {
        Path legacy = uploadDir.resolve("documents/old.pdf");
        Files.createDirectories(legacy.getParent());
        Files.writeString(legacy, "%PDF 기존 파일");

        assertThat(storage().read("documents/old.pdf").getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("%PDF 기존 파일");
    }

    @Test
    void 없는_파일은_없다고_알려준다() {
        assertThat(storage().read("documents/none.pdf").exists()).isFalse();
    }

    @Test
    void 삭제하면_파일이_지워진다() {
        EncryptingFileStorage storage = storage();
        String key = storage.saveText("지울 내용", "documents");

        storage.delete(key);

        assertThat(Files.exists(uploadDir.resolve(key))).isFalse();
    }

    @Test
    void 스프링이_FileStorage로_암호화_저장소를_주입한다() {
        new ApplicationContextRunner()
                .withUserConfiguration(LocalFileStorage.class, FileCipher.class, EncryptingFileStorage.class)
                .withPropertyValues("file.upload-dir=" + uploadDir, "file.encryption.keys=1:" + KEY)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(FileStorage.class)).isInstanceOf(EncryptingFileStorage.class);
                });
    }
}
