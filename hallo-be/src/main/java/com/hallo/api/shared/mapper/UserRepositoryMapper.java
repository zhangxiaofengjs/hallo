package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
@Mapper
public interface UserRepositoryMapper {
    List<UserRepositoryModel> getUserList(UserRepositoryParam parameter);

    int add(UserRepositoryModel user);

    int update(UserRepositoryModel user);
}
