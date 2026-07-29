package com.hallo.api.file.storage;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.config.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.io.FWFile;
import com.hallo.fw.util.FWPath;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;
import com.hallo.fw.util.FWLogUtil;

@Service
@RequiredArgsConstructor
public class LocalFileStorageService implements FileStorageService {

    private final FileConfig fileConfig;
    private final FileRepository fileRepository;

    @Override
    public FileInfo store(MultipartFile file, String userUid) {
        // 只校验文件大小，不校验文件类型（任意类型均可上传）
        if (file.getSize() > fileConfig.getMaxSize()) {
            throw new BizException("文件大小超过限制: " + (fileConfig.getMaxSize() / 1024 / 1024) + "MB");
        }

        String originalName = file.getOriginalFilename();
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf("."));
        }

        // 存储路径: {uploadDir}/{userUid}/{uuid}.{ext}
        String relativePath = userUid + "/" + FWFile.getTempFileName(ext);
        String fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).toString();

        try {
            FWFile.save(fullPath, file.getBytes());
        } catch (Exception e) {
            FWLogUtil.error(String.format("文件存储失败: %s", fullPath));
            FWLogUtil.error(e);
            throw new BizException("文件存储失败");
        }

        String prefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());

        // 写入文件表
        String url = prefix + relativePath.replace("\\", "/");
        FileRepositoryModel fileModel = new FileRepositoryModel()
                .setUid(UUID.randomUUID().toString())
                .setUserId(SecurityContext.getLoginUserId())
                .setFileName(originalName)
                .setRelativePath(relativePath)
                .setFileSize(file.getSize())
                .setMimeType(file.getContentType())
                .setCreatedUserId(SecurityContext.getLoginUserId())
                .setUpdatedUserId(SecurityContext.getLoginUserId());
        fileRepository.add(fileModel);

        return new FileInfo()
                .setFileUid(fileModel.getUid())
                .setUrl(url)
                .setFileName(originalName)
                .setFileSize(file.getSize())
                .setMimeType(file.getContentType());
    }

    @Override
    public FileInfo storeAvatar(MultipartFile file, String userUid) {
        // 头像文件大小校验由 FileService 完成，这里只做兜底
        if (file.getSize() > fileConfig.getMaxSize()) {
            throw new BizException("文件大小超过限制: " + (fileConfig.getMaxSize() / 1024 / 1024) + "MB");
        }

        String originalName = file.getOriginalFilename();
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf("."));
        }

        // 头像统一放在 avatars/ 子目录下，和用户发送的文件区分
        String relativePath = "avatars/" + FWFile.getTempFileName(ext);
        String fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).toString();

        try {
            FWFile.save(fullPath, file.getBytes());
        } catch (Exception e) {
            FWLogUtil.error(String.format("头像文件存储失败: %s", fullPath));
            FWLogUtil.error(e);
            throw new BizException("头像文件存储失败");
        }

        String prefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());

        // 写入文件表
        String url = prefix + relativePath.replace("\\", "/");
        FileRepositoryModel fileModel = new FileRepositoryModel()
                .setUid(UUID.randomUUID().toString())
                .setUserId(SecurityContext.getLoginUserId())
                .setFileName(originalName)
                .setRelativePath(relativePath)
                .setFileSize(file.getSize())
                .setMimeType(file.getContentType())
                .setCreatedUserId(SecurityContext.getLoginUserId())
                .setUpdatedUserId(SecurityContext.getLoginUserId());
        fileRepository.add(fileModel);

        return new FileInfo()
                .setFileUid(fileModel.getUid())
                .setUrl(url)
                .setFileName(originalName)
                .setFileSize(file.getSize())
                .setMimeType(file.getContentType());
    }

    @Override
    public void delete(String fileUrl) {
        if (FWString.isNullOrEmpty(fileUrl)) return;
        String relativePath = FWPath.stripPrefix(fileUrl, fileConfig.getUrlPrefix());
        String fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).toString();
        boolean deleted = FWFile.delete(fullPath);
        FWLogUtil.info(String.format("删除文件: %s - %s", fullPath, deleted ? "OK" : "FAILED"));
    }

    @Override
    public InputStream read(String fileUrl) {
        String relativePath = FWPath.stripPrefix(fileUrl, fileConfig.getUrlPrefix());
        String fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).toString();
        try {
            return new FileInputStream(new File(fullPath));
        } catch (FileNotFoundException e) {
            throw new BizException("文件不存在: " + fileUrl);
        }
    }
}
