package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.GroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class GroupRepository {
  private final GroupRepositoryMapper groupRepositoryMapper;

  /**
   * 查询群组
   *
   * @param parameter
   * @return
   */
  public List<GroupRepositoryModel> getGroupList(GroupRepositoryParam parameter) {
    List<GroupRepositoryModel> groups = groupRepositoryMapper.getGroupList(parameter);
    return groups;
  }

  /**
   * 添加群组
   *
   * @param group
   * @return
   */
  public GroupRepositoryModel addGroup(GroupRepositoryModel group) {
    groupRepositoryMapper.add(group);
    return group;
  }

  /**
   * 更新群组信息
   *
   * @param group
   * @return
   */
  public int updateGroup(GroupRepositoryModel group) {
    return groupRepositoryMapper.update(group);
  }

  /**
   * 删除群组
   *
   * @param groupId
   */
  public void deleteGroup(Long groupId) {
    groupRepositoryMapper.delete(groupId);
  }

}
