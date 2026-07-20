package com.hallo.api.shared.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.SystemConfigMapper;
import com.hallo.api.shared.mapper.model.SystemConfigModel;

@Repository
@RequiredArgsConstructor
public class SystemConfigRepository {
    private final SystemConfigMapper systemConfigMapper;

    public SystemConfigModel findByKey(String key) {
        return systemConfigMapper.findByKey(key);
    }
}
