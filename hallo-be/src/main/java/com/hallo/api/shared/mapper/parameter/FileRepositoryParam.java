package com.hallo.api.shared.mapper.parameter;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 文件查询参数
 *
 * @author shenshijia
 * @date 2026/07/17
 */
@Data
public class FileRepositoryParam {
    private List<Long> ids;
    private List<String> uids;
    private Integer userId;
    private String relativePath;
    /** 查询创建时间早于该值的文件（用于过期清理） */
    private LocalDateTime createdBefore;
}