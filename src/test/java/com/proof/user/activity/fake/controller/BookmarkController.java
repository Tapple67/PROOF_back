package com.proof.user.activity.fake.controller;

import org.springframework.http.ResponseEntity;

/** ActivityLogAspectTest용 (@RestController를 붙이면 전체 테스트에서 진짜 컨트롤러와 이름이 겹치므로 붙이지 않음)
 * 가짜 컨트롤러 — 이름이 같아야 ActivityType 표에 걸린다 */
public class BookmarkController {

	public String save(Long postingId) {
		return "ok";
	}

	public String remove(Long postingId1) {
		throw new IllegalStateException("실패한 요청");
	}

	public ResponseEntity<Void> list() {
		return ResponseEntity.badRequest().build();
	}

	public String notMapped(Long postingId) {
		return "ok";
	}
}
