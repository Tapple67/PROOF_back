package com.proof.global.file;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface FileStorage {

    /** 업로드 파일을 저장하고 저장 키를 반환한다. */
    String save(MultipartFile file, String directory);

    /** README 원문을 파일로 저장하고 저장 키를 반환한다. */
    String saveText(String content, String directory);

    /** 바이트를 그대로 저장하고 저장 키를 반환한다. extension이 없으면 확장자 없이 저장한다. */
    String saveBytes(byte[] data, String directory, String extension);

    /** 저장 키로 PDF 또는 README 원본을 읽는다. */
    Resource read(String key);

    /** 저장 키에 해당하는 파일을 삭제한다. */
    void delete(String key);

    /**
     * Python AI 서버가 같은 파일을 읽을 수 있는 위치를 반환한다.
     * 로컬 저장소는 절대 경로, S3 저장소는 s3://버킷/키 형식이다.
     */
    String locate(String key);
}
