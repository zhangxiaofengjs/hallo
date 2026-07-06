package com.hallo.api.shared.repository;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.UserGroupRepositoryMapper;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserGroupRepository {
    private final UserGroupRepositoryMapper userGroupRepositoryMapper;
    /**
   * 根据用户ID解绑群聊
   * 
   * @param uid
   * @return
   */
    public void removeUserFromGroup(Integer userId){
        userGroupRepositoryMapper.removeUserFromGroup(userId);
    } 
}
