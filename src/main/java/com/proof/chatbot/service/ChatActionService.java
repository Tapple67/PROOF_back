package com.proof.chatbot.service;

import com.proof.application.dto.ApplicationDetailResponse;
import com.proof.application.entity.ApplicationStatus;
import com.proof.application.service.ApplicationService;
import com.proof.chatbot.dto.ChatDto.ActionArgs;
import com.proof.chatbot.dto.ChatDto.ChatAction;
import com.proof.chatbot.dto.ChatDto.ChatActionRequest;
import com.proof.chatbot.dto.ChatDto.ChatActionResponse;
import com.proof.chatbot.dto.ChatDto.ChatConfirm;
import com.proof.chatbot.dto.ChatDto.ChatItem;
import com.proof.chatbot.dto.ChatDto.ChatResponse;
import com.proof.chatbot.dto.ChatDto.ItemKind;
import com.proof.chatbot.dto.ChatDto.MenuLink;
import com.proof.company.entity.ApprovalStatus;
import com.proof.company.repository.CompanyRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.interview.dto.InterviewSummaryResponse;
import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.service.InterviewService;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.service.BookmarkService;
import com.proof.posting.service.PostingService;
import com.proof.posting.service.PostingService.CompanyPostingSummary;
import com.proof.user.entity.UserRole;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

/**
 * 챗봇이 고른 작업을 실행한다.
 * <p>팀원 Service 를 호출만 하고, 항상 로그인한 회원의 권한으로 실행한다.
 * <p>조회는 바로 실행한다. 관심 공고 저장·삭제는 대상만 찾아 물어보고, 사용자가 버튼을 누르면 confirm 이 실행한다.
 */
@Service
@RequiredArgsConstructor
public class ChatActionService {

    private static final Logger log = LoggerFactory.getLogger(ChatActionService.class);
    private static final int MAX_ITEMS = 5;
    private static final int MAX_CANDIDATES = 100; // 대상 공고를 찾을 때 살펴볼 최대 개수

    private static final String BOOKMARK_ADD = "BOOKMARK_ADD";
    private static final String BOOKMARK_DELETE = "BOOKMARK_DELETE";
    private static final String MY_POSTINGS = "MY_POSTINGS";
    private static final String POSTING_APPLICANTS = "POSTING_APPLICANTS";
    private static final String NEW_APPLICANTS = "NEW_APPLICANTS";
    private static final Set<String> COMPANY_ACTIONS = Set.of(MY_POSTINGS, POSTING_APPLICANTS, NEW_APPLICANTS);

    private static final MenuLink POSTINGS = new MenuLink("POSTINGS", "공고 목록");
    private static final MenuLink APPLICATIONS = new MenuLink("APPLICATIONS", "지원 내역");
    private static final MenuLink BOOKMARKS = new MenuLink("BOOKMARKS", "관심 공고");
    private static final MenuLink INTERVIEW = new MenuLink("INTERVIEW", "모의 면접");
    private static final MenuLink COMPANY_HOME = new MenuLink("COMPANY_HOME", "채용 홈");
    private static final MenuLink APPLICANTS = new MenuLink("APPLICANTS", "지원자");

    // 프론트가 보내는 화면 정보에서 공고 상세의 공고 번호 (예: "공고 상세 화면 (/p/postings/104)")
    private static final Pattern POSTING_PAGE = Pattern.compile("/p/postings/(\\d{1,18})(?!\\d)");

    // 기업 화면에서 고른 공고 번호 (예: "지원자 화면 (/c/applicants?postingId=104)")
    private static final Pattern COMPANY_POSTING_PAGE =
            Pattern.compile("/c/(?:applicants|postings/new)\\?postingId=(\\d{1,18})(?!\\d)");

    private final PostingService postingService;
    private final ApplicationService applicationService;
    private final BookmarkService bookmarkService;
    private final InterviewService interviewService;
    private final CompanyRepository companyRepository;

    public ChatResponse run(LoginUser me, ChatAction action, String page, List<String> suggestions) {
        // Python 에서도 거르지만, 실행하는 쪽에서 회원 종류를 한 번 더 확인한다.
        if (action.name() == null || !allowed(me, action.name())) {
            return text("그 작업은 제가 대신할 수 없어요.", suggestions);
        }
        if (me.role() == UserRole.COMPANY && !approved(me)) {
            return text("기업 승인이 끝나면 볼 수 있어요.", suggestions);
        }

        Condition condition = Condition.from(action.args());
        try {
            return switch (action.name()) {
                case "SEARCH_POSTINGS" -> searchPostings(condition, suggestions);
                case "MY_APPLICATIONS" -> myApplications(me, condition, suggestions);
                case "MY_INTERVIEWS" -> myInterviews(me, suggestions);
                case "MY_BOOKMARKS" -> myBookmarks(me, suggestions);
                case BOOKMARK_ADD -> askBookmarkAdd(me, condition, page, suggestions);
                case BOOKMARK_DELETE -> askBookmarkDelete(me, condition, page, suggestions);
                case "CLOSING_POSTINGS" -> closingPostings(condition, suggestions);
                case "CLOSING_BOOKMARKS" -> closingBookmarks(me, condition, suggestions);
                case MY_POSTINGS -> myPostings(me, condition, suggestions);
                case POSTING_APPLICANTS -> applicants(me, condition, page, suggestions);
                case NEW_APPLICANTS -> newApplicants(me, condition, suggestions);
                default -> text("그 작업은 제가 대신할 수 없어요.", suggestions);
            };
        } catch (ProofException exception) {
            log.warn("챗봇 작업 실패. userId={}, action={}, code={}",
                    me.userId(), action.name(), exception.getErrorCode());
            return text(failText(exception), suggestions);
        }
    }

    /** 사용자가 버튼으로 확인한 작업을 실행한다. 두 번 눌러도 결과가 같다. */
    public ChatActionResponse confirm(LoginUser me, ChatActionRequest request) {
        if (!allowed(me, request.action())) {
            throw new ProofException(ErrorCode.FORBIDDEN);
        }
        if (me.role() == UserRole.COMPANY && !approved(me)) {
            throw new ProofException(ErrorCode.COMPANY_NOT_APPROVED);
        }

        Long postingId = request.targetId();
        try {
            // 여러 공고 중 [지원자 보기]를 누른 경우. 우리 회사 공고가 아니면 기존 조회에서 막힌다.
            if (request.action().equals(POSTING_APPLICANTS)) {
                ChatResponse result = applicantsOf(
                        me, postingId, postingService.detailForCompany(me, postingId).posting().getTitle(), List.of());
                return new ChatActionResponse(result.answer(), result.menus(), result.items());
            }

            Optional<PostingDetailResponse> saved = findById(bookmarkService.list(me), postingId);
            String answer = switch (request.action()) {
                case BOOKMARK_ADD -> {
                    if (saved.isPresent()) {
                        yield name(saved.get()) + " 공고는 이미 관심 공고예요.";
                    }
                    PostingDetailResponse posting = postingService.detail(postingId);
                    bookmarkService.save(me, postingId);
                    yield name(posting) + " 공고를 관심 공고에 저장했어요.";
                }
                case BOOKMARK_DELETE -> {
                    if (saved.isEmpty()) {
                        yield "이미 관심 공고에 없는 공고예요.";
                    }
                    bookmarkService.remove(me, postingId);
                    yield name(saved.get()) + " 공고를 관심 공고에서 뺐어요.";
                }
                default -> throw new ProofException(
                        ErrorCode.VALIDATION_FAILED, "챗봇이 할 수 없는 작업이에요.");
            };
            return new ChatActionResponse(answer, List.of(), List.of());
        } catch (ProofException exception) {
            if (exception.getErrorCode() != ErrorCode.NOT_FOUND) {
                throw exception;
            }
            return new ChatActionResponse(failText(exception), List.of(), List.of());
        }
    }

    private static boolean allowed(LoginUser me, String action) {
        return me.role() == (COMPANY_ACTIONS.contains(action) ? UserRole.COMPANY : UserRole.PERSONAL);
    }

    // 챗봇 주소는 기업 API(/api/v1/company/**)의 승인 확인을 거치지 않으므로 여기서 같은 조건을 확인한다.
    private boolean approved(LoginUser me) {
        return me.companyId() != null
                && companyRepository.existsByIdAndApprovalStatus(me.companyId(), ApprovalStatus.APPROVED);
    }

    // ---------------------------------------------------------------- 조회
    private ChatResponse searchPostings(Condition condition, List<String> suggestions) {
        Page<PostingDetailResponse> found = postingService.list(
                0, MAX_ITEMS, condition.keyword(), condition.jobCategory(), condition.careerLevel(), "", "LATEST");
        String target = condition.isEmpty() ? "게시 중인 공고" : condition.label() + " 공고";

        if (found.isEmpty()) {
            return cards(target + "를 찾지 못했어요. 다른 직무나 회사 이름으로 다시 물어봐 주세요.",
                    suggestions, POSTINGS, List.of());
        }
        return cards(foundText(target, found.getTotalElements()), suggestions, POSTINGS,
                found.getContent().stream().map(posting -> postingItem(posting, null)).toList());
    }

    // "면접 제안" 같은 지원 상태나 회사 이름을 말했으면 그것만 보여 준다.
    private ChatResponse myApplications(LoginUser me, Condition condition, List<String> suggestions) {
        List<ApplicationDetailResponse> all = applicationService.myList(me);
        if (all.isEmpty()) {
            return cards("아직 지원한 공고가 없어요.", suggestions, POSTINGS, List.of());
        }

        List<ApplicationDetailResponse> applications = all.stream()
                .filter(application -> condition.words().stream().allMatch(word -> contains(word,
                        application.getOrgName(), application.getPostingTitle(),
                        statusLabel(application.getStatus()))))
                .toList();
        if (applications.isEmpty()) {
            return cards("지원한 공고 중 " + condition.label() + " 공고는 없어요.",
                    suggestions, APPLICATIONS, List.of());
        }
        String target = condition.isEmpty() ? "지원한 공고" : "지원한 공고 중 " + condition.label() + " 공고";
        return cards(foundText(target, applications.size()), suggestions, APPLICATIONS,
                applications.stream().limit(MAX_ITEMS).map(ChatActionService::applicationItem).toList());
    }

    private ChatResponse myInterviews(LoginUser me, List<String> suggestions) {
        List<InterviewSummaryResponse> interviews = interviewService.list(me.userId());
        if (interviews.isEmpty()) {
            return cards("아직 모의 면접 기록이 없어요. 지원한 공고를 골라 연습해 보세요.",
                    suggestions, INTERVIEW, List.of());
        }
        String answer = "모의 면접 기록이 " + interviews.size() + "개 있어요."
                + (interviews.size() > MAX_ITEMS ? " 최근 " + MAX_ITEMS + "개를 보여 드릴게요." : "");
        return cards(answer, suggestions, INTERVIEW,
                interviews.stream().limit(MAX_ITEMS).map(ChatActionService::interviewItem).toList());
    }

    // 기존 관심 공고 조회와 같이 게시 중인 공고만 나온다.
    private ChatResponse myBookmarks(LoginUser me, List<String> suggestions) {
        List<PostingDetailResponse> bookmarks = bookmarkService.list(me);
        if (bookmarks.isEmpty()) {
            return noBookmarks(suggestions);
        }
        return cards(foundText("관심 공고", bookmarks.size()), suggestions, BOOKMARKS,
                bookmarks.stream().limit(MAX_ITEMS).map(posting -> postingItem(posting, null)).toList());
    }

    // 마감일이 없는 공고는 뺀다. 기존 정렬에서 맨 뒤에 나오므로 앞의 5개만 봐도 된다.
    private ChatResponse closingPostings(Condition condition, List<String> suggestions) {
        List<PostingDetailResponse> closing = postingService.list(
                        0, MAX_ITEMS, condition.keyword(), condition.jobCategory(), condition.careerLevel(),
                        "", "DEADLINE")
                .getContent().stream()
                .filter(posting -> posting.getCloseAt() != null)
                .toList();
        String target = condition.isEmpty() ? "게시 중인 공고" : condition.label() + " 공고";
        return closingCards(target, closing, suggestions, POSTINGS);
    }

    private ChatResponse closingBookmarks(LoginUser me, Condition condition, List<String> suggestions) {
        List<PostingDetailResponse> closing = bookmarkService.list(me).stream()
                .filter(posting -> posting.getCloseAt() != null && !expired(posting.getCloseAt()))
                .filter(condition::matches)
                .sorted(Comparator.comparing(PostingDetailResponse::getCloseAt))
                .limit(MAX_ITEMS)
                .toList();
        String target = condition.isEmpty() ? "관심 공고" : "관심 공고 중 " + condition.label() + " 공고";
        return closingCards(target, closing, suggestions, BOOKMARKS);
    }

    private static ChatResponse closingCards(
            String target, List<PostingDetailResponse> closing, List<String> suggestions, MenuLink menu) {
        if (closing.isEmpty()) {
            return cards(target + "에서 마감일이 정해진 공고를 찾지 못했어요.", suggestions, menu, List.of());
        }
        String answer = closing.size() == 1
                ? target + "에서 마감이 가장 가까운 공고예요."
                : target + "를 마감이 가까운 순으로 " + closing.size() + "개 보여 드릴게요.";
        return cards(answer, suggestions, menu, closing.stream()
                .map(posting -> postingItem(posting, daysLeft(posting.getCloseAt()), null))
                .toList());
    }

    // 채용 홈 화면(Company.jsx)과 같이 날짜로 센다.
    private static String daysLeft(LocalDateTime closeAt) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(), closeAt.toLocalDate());
        return days == 0 ? "오늘 마감" : "D-" + days;
    }

    // ---------------------------------------------------------------- 관심 공고 저장·삭제 (대상 찾기)
    private ChatResponse askBookmarkAdd(
            LoginUser me, Condition condition, String page, List<String> suggestions) {
        List<PostingDetailResponse> targets;
        if (condition.isEmpty()) {
            Long pageId = postingIdOf(page, POSTING_PAGE);
            if (pageId == null) {
                return text("어떤 공고를 저장할까요? 회사 이름이나 공고 제목을 알려 주세요.", suggestions);
            }
            targets = List.of(postingService.detail(pageId));
        } else {
            targets = findPostings(condition);
        }

        if (targets.isEmpty()) {
            return cards(condition.label() + " 공고를 찾지 못했어요. 회사 이름이나 공고 제목을 다시 확인해 주세요.",
                    suggestions, POSTINGS, List.of());
        }

        Set<Long> savedIds = bookmarkService.list(me).stream()
                .map(PostingDetailResponse::getId)
                .collect(Collectors.toSet());
        if (targets.size() == 1) {
            PostingDetailResponse target = targets.get(0);
            return savedIds.contains(target.getId())
                    ? cards(name(target) + " 공고는 이미 관심 공고예요.", suggestions, BOOKMARKS, List.of())
                    : ask(name(target) + " 공고를 관심 공고에 저장할까요?", BOOKMARK_ADD, target, suggestions);
        }
        // 이미 저장한 공고는 버튼 없이 보여 준다.
        return cards(chooseText(targets.size(), "저장할"), suggestions, POSTINGS,
                targets.stream().limit(MAX_ITEMS)
                        .map(posting -> savedIds.contains(posting.getId())
                                ? savedItem(posting)
                                : postingItem(posting, BOOKMARK_ADD))
                        .toList());
    }

    private ChatResponse askBookmarkDelete(
            LoginUser me, Condition condition, String page, List<String> suggestions) {
        List<PostingDetailResponse> bookmarks = bookmarkService.list(me);
        if (bookmarks.isEmpty()) {
            return noBookmarks(suggestions);
        }

        Long pageId = condition.isEmpty() ? postingIdOf(page, POSTING_PAGE) : null;
        List<PostingDetailResponse> targets = pageId != null
                ? findById(bookmarks, pageId).stream().toList()
                : bookmarks.stream().filter(condition::matches).toList();

        if (targets.isEmpty()) {
            String target = pageId != null ? "이" : condition.label();
            return cards(target + " 공고는 관심 공고에 없어요.", suggestions, BOOKMARKS, List.of());
        }
        // 어떤 공고인지 말하지 않았으면 하나뿐이어도 카드로 보여 주고 고르게 한다.
        if (targets.size() == 1 && (pageId != null || !condition.isEmpty())) {
            PostingDetailResponse target = targets.get(0);
            return ask(name(target) + " 공고를 관심 공고에서 뺄까요?", BOOKMARK_DELETE, target, suggestions);
        }
        return cards(chooseText(targets.size(), "뺄"), suggestions, BOOKMARKS,
                targets.stream().limit(MAX_ITEMS)
                        .map(posting -> postingItem(posting, BOOKMARK_DELETE))
                        .toList());
    }

    // ---------------------------------------------------------------- 기업: 우리 회사 공고와 지원자
    private ChatResponse myPostings(LoginUser me, Condition condition, List<String> suggestions) {
        List<CompanyPostingSummary> postings = postingService.listForCompany(me).stream()
                .filter(condition::matches)
                .toList();
        if (postings.isEmpty()) {
            return cards(condition.isEmpty()
                            ? "아직 등록한 공고가 없어요."
                            : "우리 회사 공고 중 " + condition.label() + " 공고를 찾지 못했어요.",
                    suggestions, COMPANY_HOME, List.of());
        }

        Map<String, Long> counts = postings.stream().collect(Collectors.groupingBy(
                ChatActionService::postingStatusLabel, LinkedHashMap::new, Collectors.counting()));
        // 상태가 한 가지뿐이면 카드에 보이므로 상태별 개수는 쓰지 않는다.
        String summary = counts.size() < 2 ? "" : counts.entrySet().stream()
                .map(entry -> entry.getKey() + " " + entry.getValue() + "개")
                .collect(Collectors.joining(", ", "\n", ""));
        String target = condition.isEmpty() ? "우리 회사 공고" : condition.label() + " 공고";

        return cards(foundText(target, postings.size()) + summary, suggestions, COMPANY_HOME,
                postings.stream().limit(MAX_ITEMS).map(posting -> companyPostingItem(posting, null)).toList());
    }

    private ChatResponse applicants(
            LoginUser me, Condition condition, String page, List<String> suggestions) {
        // 임시 저장한 공고에는 지원할 수 없으므로 뺀다.
        List<CompanyPostingSummary> postings = postingService.listForCompany(me).stream()
                .filter(posting -> posting.status() != PostingStatus.DRAFT)
                .toList();

        // 공고를 말하지 않았으면 보고 있는 공고, 그것도 없으면 지원자가 있는 공고에서 고른다.
        Long pageId = condition.isEmpty() ? postingIdOf(page, COMPANY_POSTING_PAGE) : null;
        List<CompanyPostingSummary> targets = postings.stream()
                .filter(posting -> pageId != null ? posting.id().equals(pageId) : condition.matches(posting))
                .filter(posting -> pageId != null || !condition.isEmpty() || posting.applicantCount() > 0)
                .sorted(Comparator.comparing(CompanyPostingSummary::applicantCount).reversed())
                .toList();

        if (targets.isEmpty()) {
            String answer = pageId != null
                    ? "이 공고의 지원자를 찾지 못했어요."
                    : condition.isEmpty()
                            ? "아직 지원자가 없어요."
                            : "우리 회사 공고 중 " + condition.label() + " 공고를 찾지 못했어요.";
            return cards(answer, suggestions, COMPANY_HOME, List.of());
        }
        if (targets.size() == 1) {
            return applicantsOf(me, targets.get(0).id(), targets.get(0).title(), suggestions);
        }
        return cards(chooseText(targets.size(), "지원자를 볼"), suggestions, APPLICANTS,
                targets.stream().limit(MAX_ITEMS)
                        .map(posting -> companyPostingItem(posting, POSTING_APPLICANTS))
                        .toList());
    }

    // 기업이 아직 검토하지 않은 '새 지원' 상태의 지원자가 있는 공고
    private ChatResponse newApplicants(LoginUser me, Condition condition, List<String> suggestions) {
        List<CompanyPostingSummary> postings = postingService.listForCompany(me).stream()
                .filter(posting -> posting.newApplicantCount() > 0)
                .filter(condition::matches)
                .sorted(Comparator.comparing(CompanyPostingSummary::newApplicantCount).reversed())
                .toList();
        String target = condition.isEmpty() ? "" : condition.label() + " 공고에는 ";
        if (postings.isEmpty()) {
            return cards(target + "아직 검토하지 않은 새 지원이 없어요.", suggestions, APPLICANTS, List.of());
        }

        // 한 사람이 여러 공고에 지원할 수 있어 '명'이 아니라 '건'으로 센다.
        long total = postings.stream().mapToLong(CompanyPostingSummary::newApplicantCount).sum();
        String answer = target + "새 지원이 " + total + "건 있어요."
                + (postings.size() > MAX_ITEMS
                        ? " 새 지원이 많은 공고 " + MAX_ITEMS + "개를 보여 드릴게요." : "");
        return cards(answer, suggestions, APPLICANTS,
                postings.stream().limit(MAX_ITEMS)
                        .map(posting -> companyPostingItem(posting, POSTING_APPLICANTS))
                        .toList());
    }

    // 문장은 다음 질문 때 대화 기록으로 Gemini 에 가므로, 지원자 이름과 매칭률은 카드에만 넣는다.
    private ChatResponse applicantsOf(LoginUser me, Long postingId, String title, List<String> suggestions) {
        List<ApplicationDetailResponse> applicants = applicationService.list(me, postingId);
        String target = "**" + title + "** 공고";
        if (applicants.isEmpty()) {
            return cards(target + "에는 아직 지원자가 없어요.", suggestions, APPLICANTS, List.of());
        }

        String answer = target + "의 지원자가 " + applicants.size() + "명 있어요."
                + (applicants.size() > MAX_ITEMS
                        ? " 매칭률 높은 순으로 " + MAX_ITEMS + "명을 보여 드릴게요."
                        : applicants.size() > 1 ? " 매칭률 높은 순이에요." : "");
        return cards(answer, suggestions, APPLICANTS,
                applicants.stream()
                        .sorted(Comparator.comparing(ApplicationDetailResponse::getMatchRate,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                        .limit(MAX_ITEMS)
                        .map(ChatActionService::applicantItem)
                        .toList());
    }

    // 기존 검색은 검색어를 통째로 찾으므로, 첫 낱말로 검색한 뒤 나머지 낱말로 좁힌다.
    private List<PostingDetailResponse> findPostings(Condition condition) {
        String firstWord = condition.words().isEmpty() ? "" : condition.words().get(0);
        return postingService.list(
                        0, MAX_CANDIDATES, firstWord, condition.jobCategory(), condition.careerLevel(), "", "LATEST")
                .getContent().stream()
                .filter(posting -> condition.words().stream().skip(1).allMatch(word -> contains(posting, word)))
                .toList();
    }

    private static Long postingIdOf(String page, Pattern pattern) {
        Matcher matcher = pattern.matcher(page == null ? "" : page);
        return matcher.find() ? Long.valueOf(matcher.group(1)) : null;
    }

    private static Optional<PostingDetailResponse> findById(List<PostingDetailResponse> postings, Long id) {
        return postings.stream().filter(posting -> posting.getId().equals(id)).findFirst();
    }

    // 띄어쓰기와 대소문자를 무시하고 회사·제목·직무·근무지에 낱말이 있는지 본다.
    private static boolean contains(PostingDetailResponse posting, String word) {
        return contains(word,
                posting.getOrgName(), posting.getTitle(), posting.getJobCategory(), posting.getLocation());
    }

    // 기업은 "마감", "임시 저장" 같은 공고 상태로도 찾는다.
    private static boolean contains(CompanyPostingSummary posting, String word) {
        return contains(word,
                posting.title(), posting.jobCategory(), posting.location(), postingStatusLabel(posting));
    }

    private static boolean contains(String word, String... values) {
        return Arrays.stream(values)
                .anyMatch(value -> value != null && squash(value).contains(squash(word)));
    }

    private static String squash(String value) {
        return value.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
    }

    /** 사용자가 말한 공고 조건 */
    private record Condition(String keyword, String jobCategory, String careerLevel) {

        static Condition from(ActionArgs args) {
            return args == null
                    ? new Condition("", "", "")
                    : new Condition(clean(args.keyword()), clean(args.jobCategory()), clean(args.careerLevel()));
        }

        private static String clean(String value) {
            return value == null ? "" : value.strip();
        }

        boolean isEmpty() {
            return words().isEmpty() && jobCategory.isEmpty() && careerLevel.isEmpty();
        }

        // "·" 같은 기호만 있는 낱말은 뺀다.
        List<String> words() {
            return Arrays.stream(keyword.split("\\s+"))
                    .filter(word -> word.chars().anyMatch(Character::isLetterOrDigit))
                    .toList();
        }

        String label() {
            return "**" + Stream.of(keyword, jobCategory, careerLevel)
                    .filter(value -> !value.isEmpty())
                    .collect(Collectors.joining(" ")) + "**";
        }

        boolean matches(PostingDetailResponse posting) {
            return words().stream().allMatch(word -> contains(posting, word))
                    && matches(posting.getJobCategory(), posting.getCareerLevel());
        }

        boolean matches(CompanyPostingSummary posting) {
            return words().stream().allMatch(word -> contains(posting, word))
                    && matches(posting.jobCategory(), posting.careerLevel());
        }

        // 경력은 기존 공고 검색과 같이 '무관'과 '신입·경력'도 맞는 것으로 본다.
        private boolean matches(String postingJob, String postingCareer) {
            String career = postingCareer == null ? "" : postingCareer;
            return (jobCategory.isEmpty() || jobCategory.equals(postingJob))
                    && (careerLevel.isEmpty() || career.equals("무관") || career.contains(careerLevel));
        }
    }

    // ---------------------------------------------------------------- 응답 만들기
    private static ChatItem postingItem(PostingDetailResponse posting, String action) {
        return postingItem(posting, null, action);
    }

    private static ChatItem postingItem(PostingDetailResponse posting, String note, String action) {
        return new ChatItem(
                ItemKind.POSTING, posting.getId(), posting.getTitle(), posting.getOrgName(), posting.getCloseAt(),
                expired(posting.getCloseAt()) ? "마감" : "게시 중", note, true, action);
    }

    private static ChatItem savedItem(PostingDetailResponse posting) {
        return new ChatItem(
                ItemKind.POSTING, posting.getId(), posting.getTitle(), posting.getOrgName(), posting.getCloseAt(),
                "이미 관심 공고", null, true, null);
    }

    private static ChatItem applicationItem(ApplicationDetailResponse application) {
        return new ChatItem(
                ItemKind.POSTING, application.getPostingId(), application.getPostingTitle(),
                application.getOrgName(), null, statusLabel(application.getStatus()), null,
                application.getPostingStatus() == PostingStatus.OPEN, null);
    }

    private static ChatItem interviewItem(InterviewSummaryResponse interview) {
        return new ChatItem(
                interview.status() == InterviewStatus.COMPLETED ? ItemKind.INTERVIEW_RESULT : ItemKind.INTERVIEW,
                interview.interviewId(), interview.postingTitle(), null, null,
                interviewStatusLabel(interview.status()),
                interview.createdAt().format(DateTimeFormatter.ofPattern("MM.dd HH:mm")) + " 시작", true, null);
    }

    // 모의 면접 화면(Interview.jsx)과 같은 이름
    private static String interviewStatusLabel(InterviewStatus status) {
        return switch (status) {
            case PREPARING -> "질문 준비 중";
            case IN_PROGRESS -> "진행 중";
            case FINISHING -> "결과 정리 중";
            case COMPLETED -> "완료";
            case CANCELED -> "취소";
            case FAILED -> "시작 실패";
        };
    }

    private static ChatItem companyPostingItem(CompanyPostingSummary posting, String action) {
        boolean draft = posting.status() == PostingStatus.DRAFT;
        String note = draft ? null
                : "지원자 " + posting.applicantCount() + "명"
                        + (posting.newApplicantCount() > 0 ? " (새 지원 " + posting.newApplicantCount() + "건)" : "");
        return new ChatItem(
                draft ? ItemKind.MY_DRAFT : ItemKind.MY_POSTING, posting.id(),
                posting.title() == null || posting.title().isBlank() ? "제목 없는 공고" : posting.title(),
                null, posting.closeAt(), postingStatusLabel(posting), note, true, action);
    }

    private static ChatItem applicantItem(ApplicationDetailResponse applicant) {
        String note = applicant.getMatchRate() == null ? "매칭률 없음"
                : "매칭률 " + applicant.getMatchRate().setScale(0, RoundingMode.HALF_UP) + "%";
        // 기업 화면에서는 SUBMITTED 를 '새 지원'으로 부른다.
        String status = applicant.getStatus() == ApplicationStatus.SUBMITTED
                ? "새 지원" : statusLabel(applicant.getStatus());
        return new ChatItem(
                ItemKind.APPLICANT, applicant.getApplicationId(), applicant.getApplicantName(),
                null, null, status, note, true, null);
    }

    private static boolean expired(LocalDateTime closeAt) {
        return closeAt != null && closeAt.isBefore(LocalDateTime.now());
    }

    // 채용 홈 화면(Company.jsx)과 같은 이름. 게시 중이어도 마감일이 지났으면 마감으로 본다.
    private static String postingStatusLabel(CompanyPostingSummary posting) {
        return switch (posting.status()) {
            case DRAFT -> "임시 저장";
            case OPEN -> expired(posting.closeAt()) ? "마감" : "게시 중";
            case CLOSED -> "마감";
            case HIDDEN -> "비공개";
        };
    }

    // 지원 내역 화면(Apply.jsx)과 같은 이름
    private static String statusLabel(ApplicationStatus status) {
        return switch (status) {
            case SUBMITTED -> "지원 완료";
            case REVIEWING -> "서류 검토";
            case INTERVIEW -> "면접 제안";
        };
    }

    private static String name(PostingDetailResponse posting) {
        return "**" + posting.getOrgName() + " · " + posting.getTitle() + "**";
    }

    private static String foundText(String target, long total) {
        return total > MAX_ITEMS
                ? target + "가 " + total + "개 있어요. 최근 " + MAX_ITEMS + "개를 보여 드릴게요."
                : target + "가 " + total + "개 있어요.";
    }

    private static String chooseText(int total, String verb) {
        return total > MAX_ITEMS
                ? "맞는 공고가 " + total + "개라 " + MAX_ITEMS + "개만 보여 드려요. " + verb
                        + " 공고를 고르거나, 공고 제목까지 알려 주세요."
                : verb + " 공고를 골라 주세요.";
    }

    private static String failText(ProofException exception) {
        return exception.getErrorCode() == ErrorCode.NOT_FOUND
                ? "게시가 끝났거나 찾을 수 없는 공고예요."
                : "지금은 결과를 가져오지 못했어요. 잠시 후 다시 시도해 주세요.";
    }

    private static ChatResponse noBookmarks(List<String> suggestions) {
        return cards("게시 중인 관심 공고가 없어요. 공고 상세에서 **관심 공고 저장**을 누르면 모아 볼 수 있어요.",
                suggestions, POSTINGS, List.of());
    }

    private static ChatResponse cards(
            String answer, List<String> suggestions, MenuLink menu, List<ChatItem> items) {
        return new ChatResponse(answer, suggestions, List.of(menu), items, null);
    }

    private static ChatResponse ask(
            String answer, String action, PostingDetailResponse target, List<String> suggestions) {
        ChatConfirm confirm = new ChatConfirm(
                action, target.getId(), target.getOrgName() + " · " + target.getTitle());
        return new ChatResponse(answer, suggestions, List.of(), List.of(), confirm);
    }

    private static ChatResponse text(String answer, List<String> suggestions) {
        return new ChatResponse(answer, suggestions, List.of(), List.of(), null);
    }
}
