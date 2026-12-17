package com.proof.posting.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingExtractResponse;

@Service
public class PostingExtractionService {

    private static final Logger log = LoggerFactory.getLogger(PostingExtractionService.class);

    private final RestClient pythonClient;

    public PostingExtractionService(@Qualifier("pythonClient") RestClient pythonClient) {
        this.pythonClient = pythonClient;
    }

    // Python에 공고 파일 내용을 그대로 보내 등록 화면의 칸별 값과 본문을 받는다.
    public PostingExtractResponse extract(byte[] data, String contentType) {
        PostingExtractResponse response;
        try {
            response = pythonClient.post()
                    .uri("/ocr/posting")
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(data)
                    .retrieve()
                    .body(PostingExtractResponse.class);
        } catch (RestClientException exception) {
            log.warn("공고 파일 추출 요청 실패: contentType={}, errorType={}",
                    contentType, exception.getClass().getSimpleName());
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "공고 파일을 읽지 못했어요. 직접 입력해 주세요.");
        }

        if (response == null) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "공고 파일 추출 결과가 비어 있어요.");
        }
        return response;
    }
}
