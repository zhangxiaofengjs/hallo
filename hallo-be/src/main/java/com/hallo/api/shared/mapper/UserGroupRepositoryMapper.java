package com.hallo.api.shared.mapper;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserGroupRepositoryMapper {
    int removeUserFromGroup(Integer userId);
}