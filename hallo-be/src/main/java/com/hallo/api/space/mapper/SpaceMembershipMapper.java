package com.hallo.api.space.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.space.mapper.model.SpaceMembershipModel;
import com.hallo.api.space.mapper.parameter.SpaceMembershipParam;

@Mapper
public interface SpaceMembershipMapper {
  List<SpaceMembershipModel> getList(SpaceMembershipParam param);
}
