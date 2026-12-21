package com.proof.global.file;

import com.proof.global.file.crypto.FileCipher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * 실제 저장소(로컬 폴더 또는 S3)를 감싸서 저장할 때 암호화하고 읽을 때 복호화한다.
 *
 * <p>서비스 코드는 지금처럼 FileStorage만 주입받는다. @Primary라서 이 클래스가 들어가고,
 * 생성자의 delegate에는 자기 자신이 아닌 실제 저장소가 들어간다.
 * 디스크 · S3에는 암호문만 남고, 다운로드 응답은 복호화된 원본이다.
 */
@Primary
@Component
public class EncryptingFileStorage implements FileStorage {

    private final FileStorage delegate;
    private final FileCipher cipher;

    public EncryptingFileStorage(FileStorage delegate, FileCipher cipher) {
        if (delegate instanceof EncryptingFileStorage) {
            throw new IllegalStateException("실제 파일 저장소(local 또는 s3)를 찾지 못했습니다.");
        }
        this.delegate = delegate;
        this.cipher = cipher;
    }

    /** 업로드 파일을 암호화해 저장한다. */
    @Override
    public String save(MultipartFile file, String directory) {
        String extension = StringUtils.getFilenameExtension(file.getOriginalFilename());
        try {
            return delegate.saveBytes(cipher.encrypt(file.getBytes()), directory,
                    extension == null ? null : extension.toLowerCase(Locale.ROOT));
        } catch (IOException e) {
            throw new IllegalStateException("업로드 파일 읽기 실패", e);
        }
    }

    /** README 원문을 암호화해 .md로 저장한다. */
    @Override
    public String saveText(String content, String directory) {
        return delegate.saveBytes(cipher.encrypt(content.getBytes(StandardCharsets.UTF_8)), directory, "md");
    }

    @Override
    public String saveBytes(byte[] data, String directory, String extension) {
        return delegate.saveBytes(cipher.encrypt(data), directory, extension);
    }

    /** 복호화한 원본을 돌려준다. 파일이 없으면 실제 저장소의 "없음" Resource를 그대로 돌려준다. */
    @Override
    public Resource read(String key) {
        Resource stored = delegate.read(key);
        if (!stored.exists() || !stored.isReadable()) {
            return stored;
        }
        try {
            return new ByteArrayResource(cipher.decrypt(stored.getContentAsByteArray()), key);
        } catch (IOException e) {
            throw new IllegalStateException("파일 읽기 실패: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        delegate.delete(key);
    }

    /** Python에는 암호문 위치를 넘긴다. Python이 같은 키로 직접 복호화한다. */
    @Override
    public String locate(String key) {
        return delegate.locate(key);
    }
}
