package com.proof.user.service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.JwtProvider;
import com.proof.global.security.LoginUser;
import com.proof.user.dto.LoginRequest;
import com.proof.user.dto.LoginResponse;
import com.proof.user.dto.SignUpRequest;
import com.proof.user.dto.SignUpResponse;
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

        // 4. 비밀번호 해시
        String passwordHash = passwordEncoder.encode(request.password());

        // 5. 회원 만들어 저장
        User user = userRepository.save(User.createPersonal(email, passwordHash, request.name().trim()));

        // 6. 응답
        return SignUpResponse.from(user);
	}

	@Transactional(readOnly = true)
	public LoginResponse login(LoginRequest request) {
		// 1. 이메일 정리: 앞뒤 공백 제거 + 소문자 (가입할 때 저장한 형태와 맞추기)
		String email = request.email().trim().toLowerCase();

		// 2. 회원 찾기 (기업 담당자면 회사도 같이) — 없으면 401
		User user = userRepository.findWithCompanyByEmail(email)
				.orElseThrow(() -> new ProofException(ErrorCode.INVALID_CREDENTIALS));

		// 3. 비밀번호 비교 — 틀려도 2번과 같은 401 (어느 쪽이 틀렸는지 알려 주지 않음)
		if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
			throw new ProofException(ErrorCode.INVALID_CREDENTIALS);
		}

		// 4. 토큰에 넣을 로그인 정보
		Long companyId = user.getCompany() == null ? null : user.getCompany().getId();
		LoginUser loginUser = new LoginUser(user.getId(), user.getRole(), companyId);

		// 5. 토큰 발급
		String accessToken = jwtProvider.createAccessToken(loginUser);

		// 6. 응답
		return LoginResponse.of(accessToken, jwtProvider.getAccessTokenValiditySeconds(), user);
	}
}