package com.proof.global.file;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * 로컬 폴더에 파일을 저장한다 (기본: 서버를 켠 폴더 아래 uploads/, gitignore).
 * <p>원래 파일 이름 대신 랜덤 이름(UUID)으로 저장한다 — 이름 겹침과 경로 조작("../")을 막기 위해.
 */
@Component
public class LocalFileStorage implements FileStorage {

	private final Path rootDir;
	// 추후에 application-local.properties에 저장 폴더 경로 추가하기
	public LocalFileStorage(@Value("${file.upload-dir:uploads}") String uploadDir) {
		// 절대 경로로 변경 후 정리
		this.rootDir = Path.of(uploadDir).toAbsolutePath().normalize();
	}

	@Override
	public String save(MultipartFile file, String directory) {
		// 원본 파일 이름을 가져온 뒤, 확장자 정보 추출
		String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
		// 파일명 재생성
		String key = directory + "/" + UUID.randomUUID() + (ext == null ? "" : "." + ext.toLowerCase(Locale.ROOT));
		Path target = rootDir.resolve(key).normalize();
		try {
			// 폴더 생성
			Files.createDirectories(target.getParent());
			// 파일 저장
			file.transferTo(target);
		} catch (IOException e) {
			throw new IllegalStateException("파일 저장 실패: " + key, e);
		}
		return key;
	}

	@Override
	public void delete(String key) {
		try {
			Files.deleteIfExists(rootDir.resolve(key).normalize());
		} catch (IOException ignored) {
			// 되돌리기용이라 실패해도 원래 오류를 덮지 않는다
		}
	}
}
