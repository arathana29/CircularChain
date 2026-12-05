package com.circularchain.controller;

import com.circularchain.dto.UploadDtos;
import com.circularchain.storage.StorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {

    private final StorageService storageService;

    public UploadController(StorageService storageService) {
        this.storageService = storageService;
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadDtos.UploadResponse> uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "folder", defaultValue = "lots") String folder) {
        StorageService.StoredFile stored = storageService.storeImage(file, folder);
        return ResponseEntity.status(HttpStatus.CREATED).body(new UploadDtos.UploadResponse(
                stored.path(), stored.url(), stored.size(), stored.contentType()));
    }
}
