package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SystemConfigRepositoryParam;

@Mapper
public interface SystemConfigRepositoryMapper {
  List<SystemConfigRepositoryModel> getSystemConfigList(SystemConfigRepositoryParam param);

  int update(SystemConfigRepositoryModel model);
}
