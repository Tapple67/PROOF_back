package com.proof.document.entity;

/**
 * 코드값 EXTRACT_METHOD — document_versions.extract_method
 */
public enum ExtractMethod {

	/** 텍스트 PDF 추출 */
	TEXT,
	/** OCR (스캔 PDF·이미지) */
	OCR,
	/** GitHub README·코드·PR */
	GITHUB
}
