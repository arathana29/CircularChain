package com.circularchain.dto;

public final class UploadDtos {

    private UploadDtos() {
    }

    public record UploadResponse(String path, String url, long size, String contentType) {
    }
}
