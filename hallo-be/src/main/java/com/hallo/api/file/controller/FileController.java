package com.hallo.api.file.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.file.service.FileService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/file")
@SafeResponse
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @PostMapping("/upload")
    public HttpResponse upload(@RequestParam("file") MultipartFile file) {
        FileInfo fileInfo = fileService.upload(file);
        return HttpResponse.success(fileInfo);
    }

    @PostMapping("/upload-avatar")
    public HttpResponse uploadAvatar(@RequestParam("file") MultipartFile file,
                                     @RequestParam(value = "oldAvatarUrl", required = false) String oldAvatarUrl) {
        FileInfo fileInfo = fileService.uploadAvatar(file, oldAvatarUrl);
        return HttpResponse.success(fileInfo);
    }
}
