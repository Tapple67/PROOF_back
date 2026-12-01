package com.proof.user.service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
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
}