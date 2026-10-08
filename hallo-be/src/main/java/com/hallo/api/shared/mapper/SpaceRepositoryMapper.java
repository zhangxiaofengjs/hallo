package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;

@Mapper
public interface SpaceRepositoryMapper {
  List<SpaceRepositoryModel> getList(SpaceRepositoryParam param);

  int insert(SpaceRepositoryModel space);

  int update(SpaceRepositoryModel space);
}
