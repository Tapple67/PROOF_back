package com.proof.user.service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.JwtProvider;
import com.proof.global.security.LoginUser;
import com.proof.global.security.RefreshTokenStore;
import com.proof.user.dto.AuthResult;
import com.proof.user.dto.LoginRequest;
import com.proof.user.dto.LoginResponse;
import com.proof.user.dto.SignUpRequest;
import com.proof.user.dto.SignUpResponse;
import com.proof.user.dto.TokenResponse;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service 
@RequiredArgsConstructor 
public class AuthService {

	// 영문 · 숫자 · 특수문자를 각각 1개 이상, 8~64자
	private static final Pattern PASSWORD_RULE =
			Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,64}$");

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;
	private final RefreshTokenStore refreshTokenStore;
	private final EmailVerificationService emailVerificationService;
	private final LoginAttemptService loginAttemptService;

	@Transactional
	public SignUpResponse signUp(SignUpRequest request) {
		// 1. 이메일 정리: 소문자
        String email = request.email().toLowerCase();

        // 2. 비밀번호 조합 규칙
        if (!PASSWORD_RULE.matcher(request.password()).matches()) {
            throw new ProofException(ErrorCode.INVALID_PASSWORD);
        }

        // 3. 이메일 중복
        if (userRepository.existsByEmail(email)) {
            throw new ProofException(ErrorCode.EMAIL_DUPLICATED);
        }

        // 3-1. 이메일 인증을 마쳤는지
        emailVerificationService.requireVerified(email);

        // 4. 비밀번호 해시
        String passwordHash = passwordEncoder.encode(request.password());

        // 5. 회원 만들어 저장
        User user = userRepository.save(User.createPersonal(email, passwordHash, request.name().trim()));
        emailVerificationService.consume(email);

        // 6. 응답
        return SignUpResponse.from(user);
	}

	@Transactional(readOnly = true)
	public AuthResult<LoginResponse> login(LoginRequest request) {
		// 1. 이메일 정리: 앞뒤 공백 제거 + 소문자 (가입할 때 저장한 형태와 맞추기)
		String email = request.email().trim().toLowerCase();

		// 1-1. 시도 횟수 세기 — 15분 안에 5번을 넘으면 429 (비밀번호 무차별 대입 막기)
		loginAttemptService.check(email);

		// 2. 회원 찾기 (기업 담당자면 회사도 같이) — 없으면 401
		User user = userRepository.findWithCompanyByEmail(email)
				.orElseThrow(() -> new ProofException(ErrorCode.INVALID_CREDENTIALS));

		// 3. 비밀번호 비교 — 틀려도 2번과 같은 401 (어느 쪽이 틀렸는지 알려 주지 않음)
		if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
			throw new ProofException(ErrorCode.INVALID_CREDENTIALS);
		}

		// 4. 성공했으면 센 횟수를 지우고, 토큰 발급 + 응답
		loginAttemptService.reset(email);
		return issueLogin(user);
	}

	/**
	 * 토큰 재발급 — 쿠키의 Refresh Token으로 새 Access Token을 준다.
	 * <p>Refresh Token도 새 것으로 바꾸고 이전 것은 지운다 (한 번 쓴 토큰은 다시 못 씀).
	 */
	@Transactional(readOnly = true)
	public AuthResult<TokenResponse> refresh(String refreshToken) {
		// 1. 저장소에서 꺼내면서 지우기 — 없음 · 만료 · 이미 쓴 토큰이면 401
		Long userId = refreshTokenStore.consume(refreshToken)
				.orElseThrow(() -> new ProofException(ErrorCode.REFRESH_EXPIRED));

		// 2. 회원 다시 읽기 — 역할 · 소속이 바뀌었을 수 있으므로 토큰 내용을 새로 채운다
		User user = userRepository.findWithCompanyById(userId)
				.orElseThrow(() -> new ProofException(ErrorCode.REFRESH_EXPIRED));

		// 3. 새 Access · Refresh 발급
		String accessToken = jwtProvider.createAccessToken(toLoginUser(user));
		String newRefreshToken = refreshTokenStore.issue(user.getId());
		return new AuthResult<>(new TokenResponse(accessToken, jwtProvider.getAccessTokenValiditySeconds()),
				newRefreshToken);
	}

	/** 로그아웃 — Refresh Token을 지운다 (없어도 오류 아님). Access Token은 남은 시간 동안 유효 */
	public void logout(String refreshToken) {
		refreshTokenStore.delete(refreshToken);
	}

	/** 로그인 — Access · Refresh 발급 + 로그인 응답 */
	/**
	 * 앱 소셜 로그인 마무리 — 1회용 코드로 확인한 회원에게 일반 로그인과 같은 토큰을 준다
	 * <p>코드 확인은 Controller가 {@code SocialAppCodeStore}로 한다. 회원이 그새 지워졌으면 401.
	 */
	@Transactional(readOnly = true)
	public AuthResult<LoginResponse> loginSocialApp(Long userId) {
		User user = userRepository.findWithCompanyById(userId)
				.orElseThrow(() -> new ProofException(ErrorCode.SOCIAL_LOGIN_FAILED));
		return issueLogin(user);
	}

	private AuthResult<LoginResponse> issueLogin(User user) {
		String accessToken = jwtProvider.createAccessToken(toLoginUser(user));
		String refreshToken = refreshTokenStore.issue(user.getId());
		return new AuthResult<>(
				LoginResponse.of(accessToken, jwtProvider.getAccessTokenValiditySeconds(), user), refreshToken);
	}

	/** 토큰에 넣을 로그인 정보 (sub · role · companyId) */
	private static LoginUser toLoginUser(User user) {
		Long companyId = user.getCompany() == null ? null : user.getCompany().getId();
		return new LoginUser(user.getId(), user.getRole(), companyId);
	}
}