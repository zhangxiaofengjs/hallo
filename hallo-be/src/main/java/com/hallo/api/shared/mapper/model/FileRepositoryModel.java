package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 文件模型
 *
 * @author shenshijia
 * @date 2026/07/17
 */
@Data
@Accessors(chain = true)
public class FileRepositoryModel {
    private Long id;
    private String uid;
    private Integer userId;
    private String fileName;
    private String relativePath;
    private Long fileSize;
    private String mimeType;
    private LocalDateTime createdTime;
    private LocalDateTime updatedTime;
    private Integer createdUserId;
    private Integer updatedUserId;
}