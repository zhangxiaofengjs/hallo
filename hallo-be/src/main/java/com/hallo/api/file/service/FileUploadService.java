package com.hallo.api.file.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;

/**
 * 文件上传：uuid 散列路径落盘 → 写文件表 → 组装 {@link FileInfo}。
 *
 * <p>
 * 访问地址 {@code /file/{uid}} 与存储路径解耦，不暴露 spaceUid 与真实文件名；
 * 鉴权由 {@code FileAuthInterceptor} 的登录态 cookie + 下载控制器的空间成员校验完成。
 */
@Service
@RequiredArgsConstructor
public class FileUploadService {

  private final LocalFileStorageService fileStorageService;
  private final FileRepository fileRepository;
  private final FileConfig fileConfig;

  public FileInfo upload(MultipartFile file) {
    if (file == null) {
      BizException.throwException("请选择要上传的文件");
    }

    String originalName = file.getOriginalFilename();
    String relativePath = fileStorageService.store(file);

    String uid = UUID.randomUUID().toString();
    String url = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix()) + uid;
    FileRepositoryModel fileModel = new FileRepositoryModel()
        .setUid(uid)
        .setUserId(SecurityContext.getUserId())
        .setFileName(originalName)
        .setRelativePath(relativePath)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType())
        .setCreatedUserId(SecurityContext.getUserId())
        .setUpdatedUserId(SecurityContext.getUserId());
    fileRepository.add(fileModel.setSpaceId(SpaceContext.requireSpaceId()));

    return new FileInfo()
        .setFileUid(fileModel.getUid())
        .setUrl(url)
        .setFileName(originalName)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType());
  }
}
