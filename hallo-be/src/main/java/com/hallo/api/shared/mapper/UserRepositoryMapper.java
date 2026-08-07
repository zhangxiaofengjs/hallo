package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
@Mapper
public interface UserRepositoryMapper {
    List<UserRepositoryModel> getUserList(UserRepositoryParam parameter);

    List<UserRepositoryModel> getUserListByIds(@Param("ids") List<Integer> ids);

    List<String> getFriendUids(@Param("userId") Integer userId);

    int add(UserRepositoryModel user);

    int update(UserRepositoryModel user);
}
