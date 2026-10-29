package com.hallo.api.file.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.file.service.FileDownloadService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/**
 * 文件下载路由：业务处理在 {@link FileDownloadService}，
 * 鉴权由 {@code FileAuthInterceptor}（登录态 cookie）+ 服务内空间成员校验完成；
 * 文件库节点引用的物理文件再按节点可见性判定。
 */
@RestController
@RequiredArgsConstructor
public class FileDownloadController {

  private final FileDownloadService fileDownloadService;

  @GetMapping("/file/{fileUid}")
  public ResponseEntity<?> download(HttpServletRequest request, @PathVariable String fileUid) {
    return fileDownloadService.serveFile(fileUid, request);
  }

  @GetMapping("/file/avatars/{userUid}")
  public ResponseEntity<?> downloadAvatar(HttpServletRequest request, @PathVariable String userUid) {
    return fileDownloadService.serveAvatar(userUid, request);
  }
}
