package com.circularchain.controller;

import com.circularchain.dto.UploadDtos;
import com.circularchain.exception.ApiException;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.MediaUrlService;
import com.circularchain.storage.StorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {

    private final StorageService storageService;
    private final MediaUrlService mediaUrlService;

    public UploadController(StorageService storageService, MediaUrlService mediaUrlService) {
        this.storageService = storageService;
        this.mediaUrlService = mediaUrlService;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadDtos.UploadResponse> uploadImage(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "folder", defaultValue = "lots") String folder) {
        if (principal == null || principal.accountId() == null) {
            throw ApiException.unauthorized("Please log in to upload a photo.");
        }
        Long accountId = principal.accountId();
        StorageService.StoredFile stored = storageService.storeImage(file, folder, accountId);
        // A new upload is not attached to a lot yet, so its preview link is
        // bound to the uploader account, not to a lot. The lot-bound link is
        // issued only after the lot exists.
        return ResponseEntity.status(HttpStatus.CREATED).body(new UploadDtos.UploadResponse(
                stored.path(),
                mediaUrlService.signPreview(stored.path(), accountId),
                stored.size(),
                stored.contentType()));
    }
}
