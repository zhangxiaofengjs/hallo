package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;

@Mapper
public interface UserSpaceRepositoryMapper {
  List<UserSpaceRepositoryModel> getList(UserSpaceRepositoryParam param);

  void insert(UserSpaceRepositoryModel membership);

  void update(UserSpaceRepositoryModel membership);

  void delete(@Param("userId") Long userId, @Param("spaceId") Long spaceId);
}
