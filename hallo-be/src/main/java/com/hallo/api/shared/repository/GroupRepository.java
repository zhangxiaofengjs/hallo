package com.hallo.api.shared.repository;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.GroupRepositoryMapper;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class GroupRepository {
    private final GroupRepositoryMapper groupRepositoryMapper;

    /**
   * 根据用户ID解绑群聊
   * 
   * @param uid
   * @return
   */
    public void removeUserFromGroup(Integer userId){
        groupRepositoryMapper.removeUserFromGroup(userId);
    } 


}
