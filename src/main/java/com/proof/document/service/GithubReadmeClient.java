package com.proof.document.service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class GithubReadmeClient {
	private static final Pattern REPOSITORY = Pattern.compile(
			"https://github[.]com/([A-Za-z0-9-]+)/([A-Za-z0-9_.-]+)/?");
	private static final int MAX_README_BYTES = 1024 * 1024;

	private final HttpClient client = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(5))
			.build();

	Readme fetch(String repoUrl) {
		Matcher repository = REPOSITORY.matcher(repoUrl.strip());
		if (!repository.matches() || repository.group(2).equals(".") || repository.group(2).equals("..")) {
			throw new ProofException(ErrorCode.VALIDATION_FAILED, "공개 GitHub 저장소 주소를 입력해 주세요.");
		}
		String repo = repository.group(1) + "/" + repository.group(2);
		HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + repo + "/readme"))
				.timeout(Duration.ofSeconds(15))
				.header("Accept", "application/vnd.github.raw+json")
				.header("User-Agent", "PROOF")
				.GET()
				.build();
		try {
			HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
			try (InputStream body = response.body()) {
				if (response.statusCode() == 404) {
					throw new ProofException(ErrorCode.NOT_FOUND, "공개 저장소 또는 README를 찾을 수 없습니다.");
				}
				if (response.statusCode() != 200) {
					throw new ProofException(ErrorCode.INTERNAL_ERROR, "GitHub에서 README를 가져오지 못했습니다.");
				}
				byte[] bytes = body.readNBytes(MAX_README_BYTES + 1);
				if (bytes.length > MAX_README_BYTES) {
					throw new ProofException(ErrorCode.VALIDATION_FAILED, "README는 1MB 이하만 등록할 수 있습니다.");
				}
				String content = new String(bytes, StandardCharsets.UTF_8);
				if (content.isBlank()) {
					throw new ProofException(ErrorCode.VALIDATION_FAILED, "README가 비어 있습니다.");
				}
				return new Readme("https://github.com/" + repo, content);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ProofException(ErrorCode.INTERNAL_ERROR, "README 요청이 중단되었습니다.");
		} catch (IOException e) {
			throw new ProofException(ErrorCode.INTERNAL_ERROR, "GitHub에서 README를 가져오지 못했습니다.");
		}
	}

	record Readme(String repoUrl, String content) {
	}
}
