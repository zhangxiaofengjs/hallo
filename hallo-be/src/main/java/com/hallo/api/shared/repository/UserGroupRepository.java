package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.shared.mapper.UserGroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserGroupRepository {
  private final UserGroupRepositoryMapper userGroupRepositoryMapper;

  /**
   * 获取群成员关系列表
   *
   * @param groupId
   * @return
   */
  public List<UserGroupRepositoryModel> getUserGroupList(Long groupId) {
    UserGroupRepositoryParam param = new UserGroupRepositoryParam();
    param.setGroupId(groupId);
    return userGroupRepositoryMapper.getUserGroupList(param);
  }

  /**
   * 将用户绑定到群组
   *
   * @param userGroup
   * @return
   */
  public void add(UserGroupRepositoryModel userGroup) {
    userGroupRepositoryMapper.add(userGroup);
  }

  /**
   * 更新群成员信息
   *
   * @param userGroup
   * @return
   */
  public int update(UserGroupRepositoryModel userGroup) {
    return userGroupRepositoryMapper.update(userGroup);
  }

  /**
   * 删除用户群组关系
   *
   * @param groupId
   * @param userId
   */
  public void delete(Long groupId, Long userId) {
    userGroupRepositoryMapper.delete(groupId, userId);
  }

  /**
   * 查询与指定用户同群的所有其他成员的 UID（去重，排除自己）
   */
  public List<String> getGroupMemberUids(Long userId) {
    return userGroupRepositoryMapper.getGroupMemberUids(userId);
  }

  /**
   * 查询用户在群内的角色
   *
   * @param groupId
   * @param userId
   * @return
   */
  public GroupRoleType getRole(Long groupId, Long userId) {
    UserGroupRepositoryParam param = new UserGroupRepositoryParam();
    param.setGroupId(groupId);
    param.setUserId(userId);
    List<UserGroupRepositoryModel> userGroups = userGroupRepositoryMapper.getUserGroupList(param);
    if (userGroups.size() == 1) {
      return userGroups.get(0).getRole();
    }
    return null;
  }

  /**
   * 查询群内最早加入的管理员
   *
   * @param groupId
   * @return
   */
  public Long getEarliestAdminUserId(Long groupId) {
    UserGroupRepositoryParam param = new UserGroupRepositoryParam();
    param.setGroupId(groupId);
    return userGroupRepositoryMapper.getUserGroupList(param).stream()
        .filter(m -> GroupRoleType.ADMIN.equals(m.getRole()))
        .map(UserGroupRepositoryModel::getUserId)
        .findFirst()
        .orElse(null);
  }

  /**
   * 查询群内最早加入的普通成员
   *
   * @param groupId
   * @return
   */
  public Long getEarliestMemberUserId(Long groupId) {
    UserGroupRepositoryParam param = new UserGroupRepositoryParam();
    param.setGroupId(groupId);
    return userGroupRepositoryMapper.getUserGroupList(param).stream()
        .filter(m -> GroupRoleType.MEMBER.equals(m.getRole()))
        .map(UserGroupRepositoryModel::getUserId)
        .findFirst()
        .orElse(null);
  }

}
