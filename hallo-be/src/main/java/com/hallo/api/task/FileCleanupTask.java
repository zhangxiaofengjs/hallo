package com.hallo.api.task;

import java.io.File;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.hallo.api.file.storage.FileStorageService;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.config.FileConfig;
import com.hallo.fw.io.FWFile;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;
import com.hallo.fw.util.FWLogUtil;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class FileCleanupTask {

    private final FileConfig fileConfig;
    private final FileStorageService fileStorageService;
    private final FileRepository fileRepository;

    /**
     * 每天凌晨 2 点执行文件清理：
     * 1. 查询 t_file 中超过保留期限的记录
     * 2. 删除磁盘文件 + 数据库记录
     * 3. 清理空用户目录
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void cleanup() {
        FWLogUtil.info("Starting file cleanup task...");

        LocalDateTime cutoff = LocalDateTime.now()
                .minus(fileConfig.getRetainDays(), ChronoUnit.DAYS);
        List<FileRepositoryModel> expiredFiles = fileRepository.findExpired(cutoff);

        if (!expiredFiles.isEmpty()) {
            int deleted = 0;
            for (FileRepositoryModel fileModel : expiredFiles) {
                try {
                    // 删除磁盘文件
                    String prefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());
                    fileStorageService.delete(prefix + fileModel.getRelativePath());

                    // 删除数据库记录
                    fileRepository.deleteById(fileModel.getId());
                    FWLogUtil.info(String.format("清理文件: id=%d, path=%s", fileModel.getId(), fileModel.getRelativePath()));
                    deleted++;
                } catch (Exception e) {
                    FWLogUtil.error(String.format("Failed to cleanup file id=%d: %s", fileModel.getId(), e.getMessage()));
                }
            }
            FWLogUtil.info(String.format("文件清理已完成，共清理文件 %d 个。", deleted));
        } else {
            FWLogUtil.info("没有需要清理的文件。");
        }

        // 清理空用户目录
        cleanupEmptyUserDirs();
    }

    private void cleanupEmptyUserDirs() {
        String uploadDir = fileConfig.getUploadDir();
        File dir = new File(uploadDir);
        if (!dir.exists() || !dir.isDirectory()) {
            return;
        }

        File[] userDirs = dir.listFiles(File::isDirectory);
        if (userDirs == null) return;

        for (File userDir : userDirs) {
            String[] remaining = userDir.list();
            if (remaining != null && remaining.length == 0) {
                FWFile.delete(userDir.getAbsolutePath());
                FWLogUtil.info(String.format("删除空的用户文件夹: %s", userDir.getName()));
            }
        }
    }
}
