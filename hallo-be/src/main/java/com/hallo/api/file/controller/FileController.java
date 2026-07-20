package com.hallo.api.file.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.file.storage.FileStorageService;
import com.hallo.fw.annotation.SafeResponse;
import com.hallo.fw.context.SecurityContext;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/file")
@SafeResponse
@RequiredArgsConstructor
public class FileController {

    private final FileStorageService fileStorageService;

    @PostMapping("/upload")
    public HttpResponse upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return HttpResponse.error("请选择要上传的文件");
        }
        String userUid = SecurityContext.getLoginUserUid();
        FileInfo fileInfo = fileStorageService.store(file, userUid);
        return HttpResponse.success(fileInfo);
    }
}
