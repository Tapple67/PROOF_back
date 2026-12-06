package com.proof.posting.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.BookmarkRepository;
import com.proof.posting.repository.PostingRepository;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class BookmarkService {
    private final BookmarkRepository bookmarkRepository;
    private final PostingRepository postingRepository;
    private final UserRepository userRepository;

    // 게시 중인 공고를 로그인 회원의 관심 목록에 저장
    @Transactional
    public void save(LoginUser me, Long postingId) {
        Long userId = requireUserId(me);

        postingRepository.findForUpdate(postingId)
                .filter(posting -> posting.getStatus() == PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        bookmarkRepository.saveBookmark(userId, postingId);
    }
    // 로그인 회원이 저장한 공고를 목록 응답으로 변환
    @Transactional(readOnly = true)
    public List<PostingDetailResponse> list(LoginUser me) {
        Long userId = requireUserId(me);

        return bookmarkRepository.findPostingsByUserId(userId)
                .stream()
                .map(PostingDetailResponse::from)
                .toList();
    }
    // 로그인 회원이 해당 공고에 저장한 북마크만 해제
    @Transactional
    public void remove(LoginUser me, Long postingId) {
        Long userId = requireUserId(me);
        bookmarkRepository.deleteBookmark(userId, postingId);
    }
    // 저장·조회·해제에서 사용할 로그인 회원 ID를 확인
    private Long requireUserId(LoginUser me) {
        if (me == null || !userRepository.existsById(me.userId())) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }
        return me.userId();
    }
}
