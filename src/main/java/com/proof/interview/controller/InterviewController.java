package com.proof.interview.controller;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.interview.dto.InterviewAnswerRequest;
import com.proof.interview.dto.InterviewCreateRequest;
import com.proof.interview.dto.InterviewResultResponse;
import com.proof.interview.dto.InterviewStateResponse;
import com.proof.interview.dto.InterviewSummaryResponse;
import com.proof.interview.dto.InterviewTranscriptResponse;
import com.proof.interview.service.InterviewService;
import com.proof.interview.service.InterviewVoiceService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** AI 모의 면접 — 지원자 본인만 쓴다. 기업에는 결과를 보여 주지 않는다. */
@RestController
@RequestMapping("/api/v1/mock-interviews")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviewService;
    private final InterviewVoiceService voiceService;

    // 지원 내역을 골라 면접을 시작한다. 질문은 뒤에서 만들고 SSE로 알려 준다.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InterviewStateResponse> create(
            @AuthenticationPrincipal LoginUser me, @Valid @RequestBody InterviewCreateRequest request) {
        return ApiResponse.ok(interviewService.create(me.userId(), request));
    }

    @GetMapping
    public ApiResponse<List<InterviewSummaryResponse>> list(@AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(interviewService.list(me.userId()));
    }

    @GetMapping("/{interviewId}")
    public ApiResponse<InterviewStateResponse> state(
            @AuthenticationPrincipal LoginUser me, @PathVariable("interviewId") Long interviewId) {
        return ApiResponse.ok(interviewService.state(me.userId(), interviewId));
    }

    // 연결하면 현재 상태를 바로 보내고, 바뀔 때마다 event: state로 전체 상태를 다시 보낸다.
    @GetMapping(value = "/{interviewId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events(
            @AuthenticationPrincipal LoginUser me, @PathVariable("interviewId") Long interviewId) {
        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no") // Nginx가 모아 뒀다가 보내지 않게
                .body(interviewService.subscribe(me.userId(), interviewId));
    }

    @PostMapping("/{interviewId}/turns/{turnId}/answer")
    public ApiResponse<InterviewStateResponse> answer(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("interviewId") Long interviewId,
            @PathVariable("turnId") Long turnId,
            @Valid @RequestBody InterviewAnswerRequest request) {
        return ApiResponse.ok(interviewService.answer(me.userId(), interviewId, turnId, request.answer()));
    }

    // 지금 질문을 읽은 음성(WAV). 공통 응답 형식으로 감싸지 않고 음성 파일을 그대로 보낸다.
    @GetMapping("/{interviewId}/turns/{turnId}/speech")
    public ResponseEntity<byte[]> speech(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("interviewId") Long interviewId,
            @PathVariable("turnId") Long turnId) {
        byte[] audio = voiceService.speakQuestion(me.userId(), interviewId, turnId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("audio/wav"))
                .cacheControl(CacheControl.noStore())
                .body(audio);
    }

    // 녹음한 답변을 글로 바꾼다. 답변 제출은 answer가 따로 한다.
    @PostMapping("/{interviewId}/turns/{turnId}/transcription")
    public ApiResponse<InterviewTranscriptResponse> transcription(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("interviewId") Long interviewId,
            @PathVariable("turnId") Long turnId,
            @RequestParam(name = "audio", required = false) MultipartFile audio) {
        return ApiResponse.ok(voiceService.transcribe(me.userId(), interviewId, turnId, audio));
    }

    @PostMapping("/{interviewId}/finish")
    public ApiResponse<InterviewStateResponse> finish(
            @AuthenticationPrincipal LoginUser me, @PathVariable("interviewId") Long interviewId) {
        return ApiResponse.ok(interviewService.finish(me.userId(), interviewId));
    }

    @GetMapping("/{interviewId}/result")
    public ApiResponse<InterviewResultResponse> result(
            @AuthenticationPrincipal LoginUser me, @PathVariable("interviewId") Long interviewId) {
        return ApiResponse.ok(interviewService.result(me.userId(), interviewId));
    }

    // 끝난 면접 기록을 문답 · 점수 · 피드백과 함께 지운다.
    @DeleteMapping("/{interviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal LoginUser me, @PathVariable("interviewId") Long interviewId) {
        interviewService.delete(me.userId(), interviewId);
    }
}
