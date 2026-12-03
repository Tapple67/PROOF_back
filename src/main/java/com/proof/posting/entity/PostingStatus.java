package com.proof.posting.entity;

/**
 * 코드값 POSTING_STATUS — postings.status
 */
public enum PostingStatus {

	/** 임시 저장 */
	DRAFT,
	/** 게시 중 */
	OPEN,
	/** 마감 */
	CLOSED,
	/** 비공개 (신고 처리) */
	HIDDEN
}
