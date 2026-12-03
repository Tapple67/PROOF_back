package com.proof.global.file;

import org.springframework.web.multipart.MultipartFile;

/**
 * 업로드 파일 저장소. DB에는 파일이 아니라 save가 돌려준 저장 경로(키)만 넣는다.
 * <p>1차는 로컬 폴더(LocalFileStorage), 나중에 S3 구현으로 바꿔도 서비스 코드는 그대로 둔다.
 */
public interface FileStorage {

	/** 파일을 저장하고, DB에 넣을 저장 경로(키)를 돌려준다. 예: "companies/3f2a....pdf" */
	String save(MultipartFile file, String directory);

	/** 저장한 파일 삭제 (DB 저장이 실패했을 때 되돌리기용) */
	void delete(String key);
}
