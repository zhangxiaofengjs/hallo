package com.hallo.api.file.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.file.dto.DocumentFolderRequest;
import com.hallo.api.file.dto.DocumentRenameRequest;
import com.hallo.api.file.service.DocumentService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 空间文件库：目录浏览、新建文件夹、上传、重命名、删除/回收站。
 * <p>
 * 权限判定在服务层完成，异常由 {@link SafeResponse} 统一包装。
 */
@RestController
@RequestMapping("/api/document")
@SafeResponse
@RequiredArgsConstructor
public class DocumentController {

  private final DocumentService documentService;

  /** 首页根目录（一个空间可以有多个根） */
  @GetMapping("/roots")
  public HttpResponse roots() {
    return HttpResponse.success(documentService.listRoots());
  }

  /** 列目录内容 */
  @GetMapping("/children")
  public HttpResponse children(@RequestParam String parentUid,
      @RequestParam(defaultValue = "") String keyword) {
    return HttpResponse.success(documentService.listChildren(parentUid, keyword));
  }

  /** 新建文件夹（parentUid 为空 = 根目录） */
  @PostMapping("/folder")
  public HttpResponse createFolder(@RequestBody DocumentFolderRequest request) {
    return HttpResponse.success(
        documentService.createFolder(request.getParentUid(), request.getName()));
  }

  /** 上传文件到目录 */
  @PostMapping("/upload")
  public HttpResponse upload(@RequestParam("file") MultipartFile file,
      @RequestParam(required = false) String parentUid) {
    return HttpResponse.success(documentService.upload(parentUid, file));
  }

  /** 重命名 */
  @PutMapping("/{uid}/name")
  public HttpResponse rename(@PathVariable String uid, @RequestBody DocumentRenameRequest request) {
    documentService.rename(uid, request.getName());
    return HttpResponse.success(null);
  }

  /** 删除：整棵子树进回收站，返回批次号 */
  @DeleteMapping("/{uid}")
  public HttpResponse remove(@PathVariable String uid) {
    return HttpResponse.success(documentService.remove(uid));
  }

  /** 回收站列表（按查看权限过滤） */
  @GetMapping("/trash")
  public HttpResponse trash() {
    return HttpResponse.success(documentService.listTrash());
  }

  /** 按批次还原 */
  @PostMapping("/trash/{batch}/restore")
  public HttpResponse restore(@PathVariable String batch) {
    documentService.restore(batch);
    return HttpResponse.success(null);
  }

  /** 按批次彻底删除 */
  @DeleteMapping("/trash/{batch}")
  public HttpResponse purge(@PathVariable String batch) {
    documentService.purge(batch);
    return HttpResponse.success(null);
  }
}
