package com.hallo.api.shared.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.hallo.api.shared.mapper.model.SystemConfigModel;

@Mapper
public interface SystemConfigMapper {
    SystemConfigModel findByKey(String key);
}
