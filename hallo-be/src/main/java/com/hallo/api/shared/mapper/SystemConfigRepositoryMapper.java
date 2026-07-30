package com.hallo.api.shared.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;

@Mapper
public interface SystemConfigRepositoryMapper {
    SystemConfigRepositoryModel getByKey(String key);
}
