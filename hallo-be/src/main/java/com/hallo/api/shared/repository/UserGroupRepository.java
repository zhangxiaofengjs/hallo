package com.hallo.api.shared.repository;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.shared.mapper.UserGroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserGroupRepository {
  private final UserGroupRepositoryMapper userGroupRepositoryMapper;

  /**
   * 获取群成员关系列表
   *
   * @param param
   * @return
   */
  public List<UserGroupRepositoryModel> getUserGroupList(UserGroupRepositoryParam param) {
    param.setSpaceId(SpaceContext.requireSpaceId());
    return userGroupRepositoryMapper.getUserGroupList(param);
  }

  /**
   * 根据群 uid 获取群内所有成员的 uid 列表
   *
   * @param groupUid
   * @return
   */
  public List<String> getGroupUserUids(String groupUid) {
    UserGroupRepositoryParam param = new UserGroupRepositoryParam();
    param.setGroupUid(groupUid);
    return getUserGroupList(param).stream()
        .map(UserGroupRepositoryModel::getUserUid)
        .collect(Collectors.toList());
  }

  /**
   * 将用户绑定到群组
   *
   * @param userGroup
   * @return
   */
  public void add(UserGroupRepositoryModel userGroup) {
    userGroup.setSpaceId(SpaceContext.requireSpaceId());
    userGroupRepositoryMapper.add(userGroup);
  }

  /**
   * 更新群成员信息
   *
   * @param userGroup
   * @return
   */
  public int update(UserGroupRepositoryModel userGroup) {
    userGroup.setSpaceId(SpaceContext.requireSpaceId());
    return userGroupRepositoryMapper.update(userGroup);
  }

  /**
   * 删除用户群组关系
   *
   * @param groupId
   * @param userId
   */
  public void delete(Long groupId, Long userId) {
    if (groupId == null && userId == null) {
      return;
    }
    userGroupRepositoryMapper.delete(groupId, userId, SpaceContext.requireSpaceId());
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
    return getUserGroupList(param).stream()
        .filter(m -> userId.equals(m.getUserId()))
        .map(UserGroupRepositoryModel::getRole)
        .findFirst()
        .orElse(null);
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
    return getUserGroupList(param).stream()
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
    return getUserGroupList(param).stream()
        .filter(m -> GroupRoleType.MEMBER.equals(m.getRole()))
        .map(UserGroupRepositoryModel::getUserId)
        .findFirst()
        .orElse(null);
  }
}
