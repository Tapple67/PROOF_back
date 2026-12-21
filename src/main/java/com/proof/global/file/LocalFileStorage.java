package com.proof.global.file;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Component
public class LocalFileStorage implements FileStorage {

    private final Path rootDir;

    public LocalFileStorage(@Value("${file.upload-dir:uploads}") String uploadDir) {
        this.rootDir = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    /** 업로드 파일을 저장하고 DB에 넣을 저장 키를 반환한다. */
    @Override
    public String save(MultipartFile file, String directory) {
        String extension = StringUtils.getFilenameExtension(file.getOriginalFilename());
        String suffix = extension == null ? "" : "." + extension.toLowerCase(Locale.ROOT);
        String key = directory + "/" + UUID.randomUUID() + suffix;
        Path target = resolve(key);

        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
            return key;
        } catch (IOException e) {
            throw new IllegalStateException("파일 저장 실패: " + key, e);
        }
    }

    /** GitHub에서 가져온 README 원문을 .md 파일로 저장한다. */
    @Override
    public String saveText(String content, String directory) {
        String key = directory + "/" + UUID.randomUUID() + ".md";
        Path target = resolve(key);

        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, content);
            return key;
        } catch (IOException e) {
            delete(key);
            throw new IllegalStateException("파일 저장 실패: " + key, e);
        }
    }

    /** 바이트(암호문 등)를 그대로 저장한다. */
    @Override
    public String saveBytes(byte[] data, String directory, String extension) {
        String suffix = StringUtils.hasText(extension) ? "." + extension.toLowerCase(Locale.ROOT) : "";
        String key = directory + "/" + UUID.randomUUID() + suffix;
        Path target = resolve(key);

        try {
            Files.createDirectories(target.getParent());
            Files.write(target, data);
            return key;
        } catch (IOException e) {
            delete(key);
            throw new IllegalStateException("파일 저장 실패: " + key, e);
        }
    }

    /** 저장 키에 해당하는 원본 파일을 읽을 수 있도록 반환한다. */
    @Override
    public Resource read(String key) {
        return new FileSystemResource(resolve(key));
    }

    /** 저장 키에 해당하는 파일을 삭제한다. */
    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ignored) {
            // 정리 중 발생한 오류가 기존 예외를 덮지 않도록 한다.
        }
    }

    /** 같은 PC(또는 같은 볼륨을 붙인 컨테이너)의 Python이 읽을 절대 경로를 반환한다. */
    @Override
    public String locate(String key) {
        return resolve(key).toString();
    }

    private Path resolve(String key) {
        Path path = rootDir.resolve(key).normalize();

        if (!path.startsWith(rootDir) || path.equals(rootDir)) {
            throw new IllegalArgumentException("올바르지 않은 파일 저장 키입니다.");
        }

        return path;
    }
}
