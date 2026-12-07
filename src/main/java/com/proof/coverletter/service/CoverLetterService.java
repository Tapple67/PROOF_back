package com.proof.coverletter.service;

import com.proof.coverletter.dto.CoverLetterDto.*;
import com.proof.coverletter.entity.CoverLetterAnswer;
import com.proof.coverletter.repository.CoverLetterAnswerRepository;
import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.user.repository.UserRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CoverLetterService {

    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final CoverLetterAnswerRepository answers;
    private final PostingRepository postings;
    private final UserRepository users;

    public List<Summary> list(Long userId) {
        return documents.findAllByUser_IdAndDocTypeOrderByIdDesc(userId, DocType.COVER_LETTER)
                .stream().map(CoverLetterService::summary).toList();
    }

    public Detail detail(Long userId, Long documentId, Long versionId) {
        Document document = documents.findByIdAndUser_Id(documentId, userId)
                .filter(item -> item.getDocType() == DocType.COVER_LETTER).orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
        return detail(document, versionId);
    }

    @Transactional
    public Detail create(Long userId, CreateRequest request) {
        validateQuestions(request.answers());

        Posting posting = openPosting(request.postingId());
        Document document = documents.save(Document.createCoverLetter(
                users.findById(userId).orElseThrow(() -> new ProofException(ErrorCode.UNAUTHORIZED)),
                request.title().strip(),posting));

        DocumentVersion firstVersion = saveVersion(document, 1, request.answers());
        return detail(document, firstVersion.getId());
    }

    // 선택한 수정본의 문항과 답변을 다른 공고의 최초 작성본으로 복사한다.
    @Transactional
    public Detail copy(Long userId, Long documentId, Long versionId, CopyRequest request) {
        DocumentVersion source = versions
                .findByIdAndDocument_IdAndDocument_User_Id(versionId, documentId, userId)
                .filter(version -> version.getDocument().getDocType() == DocType.COVER_LETTER)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        Document original = source.getDocument();
        if (original.getPosting() != null && Objects.equals(original.getPosting().getId(), request.postingId())) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "같은 공고라면 수정본을 추가해 주세요.");
        }

        List<AnswerInput> copiedAnswers = readAnswers(source);
        if (copiedAnswers.isEmpty()) {
            throw new ProofException(ErrorCode.CONFLICT, "복사할 답변이 없습니다.");
        }

        Posting targetPosting = openPosting(request.postingId());
        Document copy = documents.save(Document.createCoverLetter(
                original.getUser(), request.title().strip(), targetPosting));

        DocumentVersion firstVersion = saveVersion(copy, 1, copiedAnswers);
        return detail(copy, firstVersion.getId());
    }

    // 같은 자소서의 기존 답변을 보존하고 다음 버전을 추가한다.
    @Transactional
    public Detail revise(Long userId, Long documentId, RevisionRequest request) {
        validateQuestions(request.answers());

        Document document = documents.findOwnedDocumentForUpdate(documentId, userId)
                .filter(item -> item.getDocType() == DocType.COVER_LETTER).orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        List<DocumentVersion> history = versions.findAllByDocument_IdOrderByVersionNoDesc(documentId);
        int nextVersionNo = history.isEmpty() ? 1 : history.get(0).getVersionNo() + 1;

        DocumentVersion revision = saveVersion(document, nextVersionNo, request.answers());
        return detail(document, revision.getId());
    }

    private DocumentVersion saveVersion(Document document, int versionNo, List<AnswerInput> input) {
        DocumentVersion version = versions.save(DocumentVersion.createCoverLetter(document, versionNo));

        answers.saveAll(input.stream()
                .map(answer -> CoverLetterAnswer.create(
                        version,
                        answer.questionNo(),
                        answer.question(),
                        answer.answer(),
                        answer.charLimit())).toList());
        return version;
    }

    private Detail detail(Document document, Long versionId) {
        List<DocumentVersion> history = versions.findAllByDocument_IdOrderByVersionNoDesc(document.getId());
        if (history.isEmpty()) {
            throw new ProofException(ErrorCode.NOT_FOUND, "자기소개서 버전을 찾을 수 없습니다.");
        }

        DocumentVersion selected = versionId == null ? history.get(0) : history.stream()
                        .filter(version -> version.getId().equals(versionId))
                        .findFirst()
                        .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        return new Detail(
                summary(document),
                history.stream().map(CoverLetterService::version).toList(),
                version(selected),
                readAnswers(selected));
    }

    private List<AnswerInput> readAnswers(DocumentVersion version) {
        return answers.findAllByVersion_IdOrderByQuestionNoAsc(version.getId())
                .stream()
                .map(answer -> new AnswerInput(
                        answer.getQuestionNo(),
                        answer.getQuestion(),
                        answer.getAnswer(),
                        answer.getCharLimit()))
                .toList();
    }

    private static void validateQuestions(List<AnswerInput> input) {
        Set<Integer> numbers = new HashSet<>();

        for (AnswerInput answer : input) {
            if (!numbers.add(answer.questionNo())) {
                throw new ProofException(ErrorCode.VALIDATION_FAILED, "문항 번호가 중복되었습니다.");
            }
        }
    }

    private Posting openPosting(Long postingId) {
        return postings.findByIdAndStatus(postingId, PostingStatus.OPEN)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND, "게시 중인 공고를 찾을 수 없습니다."));
    }

    private static Summary summary(Document document) {
        Posting posting = document.getPosting();

        return new Summary(
                document.getId(),
                posting == null ? null : posting.getId(),
                posting == null ? null : posting.getTitle(),
                document.getTitle());
    }

    private static Version version(DocumentVersion version) {
        return new Version(version.getId(), version.getVersionNo());
    }
}