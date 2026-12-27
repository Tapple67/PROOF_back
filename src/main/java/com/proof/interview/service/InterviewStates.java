package com.proof.interview.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.interview.dto.InterviewStateResponse;
import com.proof.interview.entity.MockInterview;
import com.proof.interview.repository.MockInterviewRepository;
import com.proof.interview.repository.MockInterviewTurnRepository;

import lombok.RequiredArgsConstructor;

/** 면접의 현재 상태를 읽는다. 소유자 확인은 부르는 쪽에서 한다. */
@Component
@RequiredArgsConstructor
public class InterviewStates {

    private final MockInterviewRepository interviews;
    private final MockInterviewTurnRepository turns;

    @Transactional(readOnly = true)
    public InterviewStateResponse read(Long interviewId) {
        MockInterview interview = interviews.findById(interviewId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
        return InterviewStateResponse.of(interview, turns.findAllByInterview_IdOrderByTurnNo(interviewId));
    }
}
