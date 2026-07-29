package com.hallo.api.file.service;

import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.file.storage.FileStorageService;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.config.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FileService {

    private static final Set<String> AVATAR_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");
    private static final long AVATAR_MAX_SIZE = 5 * 1024 * 1024; // 5MB

    private final FileStorageService fileStorageService;
    private final FileRepository fileRepository;
    private final FileConfig fileConfig;

    public FileInfo upload(MultipartFile file) {
        if (file == null) {
            BizException.throwException("请选择要上传的文件");
        }
        return fileStorageService.store(file, SecurityContext.getLoginUserUid());
    }

    public FileInfo uploadAvatar(MultipartFile file, String oldAvatarUrl) {
        if (file == null || file.isEmpty()) {
            BizException.throwException("请选择要上传的头像文件");
        }
        if (file.getSize() > AVATAR_MAX_SIZE) {
            BizException.throwException("头像文件大小不能超过5MB");
        }

        String originalFilename = file.getOriginalFilename();
        String ext = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase(Locale.ROOT);
        }
        if (!AVATAR_EXTENSIONS.contains(ext)) {
            BizException.throwException("仅支持 jpg、jpeg、png、gif、webp 格式的图片");
        }

        // 重新上传：删除旧头像文件
        if (oldAvatarUrl != null && !oldAvatarUrl.isEmpty()) {
            String oldRelativePath = FWPath.stripPrefix(oldAvatarUrl, fileConfig.getUrlPrefix());
            Integer userId = SecurityContext.getLoginUserId();
            FileRepositoryModel oldFile = fileRepository.getByUserIdAndRelativePath(userId, oldRelativePath);
            if (oldFile != null) {
                String fullUrl = fileConfig.getUrlPrefix() + oldFile.getRelativePath();
                fileStorageService.delete(fullUrl);
                fileRepository.delete(oldFile.getId());
            }
        }

        return fileStorageService.storeAvatar(file, SecurityContext.getLoginUserUid());
    }
}
