package com.proof.document.controller;

import com.proof.document.dto.*;
import com.proof.document.entity.DocType;
import com.proof.document.service.DocumentService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/documents")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentDetailResponse> createPdf(
            @AuthenticationPrincipal LoginUser me,
            @Valid @ModelAttribute DocumentCreateRequest request) {
        return ApiResponse.ok(service.createPdf(me.userId(), request));
    }

    @PostMapping(value = "/github", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentDetailResponse> createGithub(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody DocumentGithubCreateRequest request) {
        return ApiResponse.ok(service.createGithub(me.userId(), request));
    }

    @PostMapping(value = "/{documentId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DocumentDetailResponse> addPdfVersion(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("documentId") Long documentId,
            @Valid @ModelAttribute DocumentVersionCreateRequest request) {
        return ApiResponse.ok(service.addPdfVersion(me.userId(), documentId, request));
    }

    @GetMapping
    public ApiResponse<List<DocumentListResponse>> list(
            @AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(service.list(me.userId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<DocumentDetailResponse> detail(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("id") Long id) {
        return ApiResponse.ok(service.detail(me.userId(), id));
    }

    @GetMapping("/{id}/versions/{versionId}/original")
    public ResponseEntity<Resource> original(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("id") Long id,
            @PathVariable("versionId") Long versionId) {
        DocumentService.OriginalFile file = service.original(me.userId(), id, versionId);
        MediaType contentType = file.docType() == DocType.GITHUB
                ? new MediaType("text", "plain", StandardCharsets.UTF_8)
                : MediaType.APPLICATION_PDF;

        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.fileName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(file.resource());
    }

    @PatchMapping("/{id}")
    public ApiResponse<DocumentDetailResponse> rename(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("id") Long id,
            @Valid @RequestBody DocumentUpdateRequest request) {
        return ApiResponse.ok(service.rename(me.userId(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("id") Long id) {
        service.delete(me.userId(), id);
    }
}