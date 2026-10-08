package com.hallo.api.system.space.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.system.space.mapper.model.SystemSpaceMemberModel;
import com.hallo.api.system.space.mapper.parameter.SystemSpaceMemberParam;

@Mapper
public interface SystemSpaceMapper {
  List<SystemSpaceMemberModel> getMembers(SystemSpaceMemberParam param);

  int countMembers(@Param("spaceId") Long spaceId);
}
