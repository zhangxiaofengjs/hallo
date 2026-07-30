package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class SystemConfigRepositoryModel {
    private Long id;
    private String key;
    private String value;
    private String comment;
    private Integer createdUserId;
    private Integer updatedUserId;
    private LocalDateTime createdTime;
    private LocalDateTime updatedTime;
}
