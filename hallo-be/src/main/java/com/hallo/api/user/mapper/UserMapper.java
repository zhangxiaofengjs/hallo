package com.hallo.api.user.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;


import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.api.user.mapper.parameter.UserParameter;

@Mapper
public interface UserMapper {
  List<UserModel> getUserList(UserParameter parameter);

  int updateUserStatusById(@Param("id") Integer id, @Param("status") UserStatus status);

  int insertUser(UserModel user);

  int updateUser(UserModel user);
}
