package com.proof.interview.service;

import java.io.IOException;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.interview.client.InterviewAiClient;
import com.proof.interview.client.InterviewAiException;
import com.proof.interview.dto.InterviewStateResponse;
import com.proof.interview.dto.InterviewStateResponse.Question;
import com.proof.interview.dto.InterviewTranscriptResponse;

import lombok.RequiredArgsConstructor;

/** 모의 면접 음성 — 질문을 읽어 주고 답변을 받아쓴다. 음성은 저장하지 않는다. */
@Service
@RequiredArgsConstructor
public class InterviewVoiceService {

    private static final Logger log = LoggerFactory.getLogger(InterviewVoiceService.class);

    /** 브라우저가 녹음하는 형식 (Chrome · Edge · Firefox: webm · ogg, Safari: mp4) */
    private static final Set<String> AUDIO_TYPES = Set.of("audio/webm", "audio/ogg", "audio/mp4", "audio/wav");

    private final InterviewService interviewService;
    private final InterviewAiClient ai;

    public byte[] speakQuestion(Long userId, Long interviewId, Long turnId) {
        String question = currentQuestion(userId, interviewId, turnId).question();
        try {
            return ai.speak(question);
        } catch (InterviewAiException exception) {
            throw failed(interviewId, exception);
        }
    }

    // 받아쓴 글만 돌려준다. 지원자가 확인하고 고친 뒤 답변 API로 제출한다.
    public InterviewTranscriptResponse transcribe(Long userId, Long interviewId, Long turnId, MultipartFile audio) {
        currentQuestion(userId, interviewId, turnId);
        MediaType type = audioType(audio);
        try {
            return new InterviewTranscriptResponse(ai.transcribe(audio.getBytes(), type));
        } catch (InterviewAiException | IOException exception) {
            throw failed(interviewId, exception);
        }
    }

    private Question currentQuestion(Long userId, Long interviewId, Long turnId) {
        InterviewStateResponse state = interviewService.state(userId, interviewId);
        if (state.current() == null || !state.current().turnId().equals(turnId)) {
            throw new ProofException(ErrorCode.CONFLICT, "지금 답할 수 있는 질문이 아니에요.");
        }
        return state.current();
    }

    // 'audio/webm;codecs=opus'처럼 붙는 코덱 정보는 뗀다.
    private static MediaType audioType(MultipartFile audio) {
        if (audio == null || audio.isEmpty()) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "녹음된 내용이 없어요.");
        }
        try {
            MediaType type = MediaType.parseMediaType(String.valueOf(audio.getContentType()));
            String name = type.getType() + "/" + type.getSubtype();
            if (AUDIO_TYPES.contains(name)) {
                return MediaType.parseMediaType(name);
            }
        } catch (InvalidMediaTypeException exception) {
            log.debug("면접 녹음 형식을 읽지 못함: {}", audio.getContentType());
        }
        throw new ProofException(ErrorCode.VALIDATION_FAILED, "지원하지 않는 녹음 형식이에요.");
    }

    private static ProofException failed(Long interviewId, Exception exception) {
        log.warn("면접 음성 처리 실패: interviewId={}, reason={}", interviewId, exception.getMessage());
        return new ProofException(ErrorCode.VOICE_FAILED);
    }
}
