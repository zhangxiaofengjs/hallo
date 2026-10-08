package com.hallo.api.space.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.space.dto.SpaceDto;
import com.hallo.api.space.dto.SpaceMemberDto;
import com.hallo.api.space.mapper.SpaceMembershipMapper;
import com.hallo.api.space.mapper.model.SpaceMembershipModel;
import com.hallo.api.space.mapper.parameter.SpaceMembershipParam;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.TxUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SpaceService {
  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final SpaceMembershipMapper spaceMembershipMapper;
  private final UserCache userCache;
  private final SystemConfigRepository systemConfigRepository;
  private final SpaceCache spaceCache;

  /**
   * 注册默认空间：owner，不做自建数上限检查
   */
  @Transactional(rollbackFor = Exception.class)
  public void createSpace(String userUid, String name, SpaceRoleType role) {
    User user = userCache.getUser(userUid);
    if (user == null || user.getId() == null) {
      BizException.throwException("用户不存在");
    }
    Long userId = user.getId();
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setUid(UUID.randomUUID().toString());
    space.setName(name);
    space.setCreatedUserId(userId);
    space.setUpdatedUserId(userId);
    Long spaceId = spaceRepository.insert(space);
    userSpaceRepository.insert(new UserSpaceRepositoryModel()
        .setUserId(userId).setSpaceId(spaceId).setRole(role)
        .setCreatedUserId(userId).setUpdatedUserId(userId));
  }

  /**
   * 用户自建空间：受 space.max-user-created 节制，创建者即 owner
   */
  @Transactional(rollbackFor = Exception.class)
  public SpaceDto createUserSpace(String userUid, String name, String description) {
    User user = userCache.getUser(userUid);
    if (user == null || user.getId() == null) {
      BizException.throwException("用户不存在");
    }
    if (name == null || name.trim().isEmpty()) {
      BizException.throwException("空间名称不能为空");
    }
    Long userId = user.getId();
    int max = systemConfigRepository.getValue(SystemConfigKey.SPACE_MAX_USER_CREATED.getKey(), 1);
    long ownedCount = userSpaceRepository.getList(new UserSpaceRepositoryParam()
        .setUserId(userId)).stream()
        .filter(m -> m.getRole() == SpaceRoleType.OWNER)
        .count();
    if (ownedCount >= max) {
      BizException.throwException("自建空间数已达上限");
    }
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setUid(UUID.randomUUID().toString());
    space.setName(name.trim());
    space.setDescription(description);
    space.setCreatedUserId(userId);
    space.setUpdatedUserId(userId);
    Long spaceId = spaceRepository.insert(space);
    userSpaceRepository.insert(new UserSpaceRepositoryModel()
        .setUserId(userId).setSpaceId(spaceId).setRole(SpaceRoleType.OWNER)
        .setCreatedUserId(userId).setUpdatedUserId(userId));
    return new SpaceDto()
        .setSpaceId(spaceId)
        .setSpaceUid(space.getUid())
        .setName(space.getName())
        .setAvatar(space.getAvatar())
        .setRole(SpaceRoleType.OWNER);
  }

  /**
   * 空间成员列表（仅当前空间）
   */
  public List<SpaceMemberDto> listMembers() {
    Long spaceId = spaceRepository.requireSpaceId(SpaceContext.requireSpaceUid());
    return spaceMembershipMapper.getList(new SpaceMembershipParam().setSpaceId(spaceId)).stream()
        .map(m -> new SpaceMemberDto()
            .setUserId(m.getUserId())
            .setUserUid(m.getUserUid())
            .setNickname(m.getNickname())
            .setAvatar(m.getAvatar())
            .setRole(m.getRole()))
        .toList();
  }

  /**
   * 更新成员角色（全局 admin 或空间 owner；最后一位 owner 不可降级）
   */
  @Transactional(rollbackFor = Exception.class)
  public void updateMemberRole(Long targetUserId, SpaceRoleType role) {
    if (role == null) {
      BizException.throwException("无效的角色:{}", role);
    }
    Long spaceId = spaceRepository.requireSpaceId(SpaceContext.requireSpaceUid());
    String spaceUid = SpaceContext.requireSpaceUid();
    List<SpaceMembershipModel> members = spaceMembershipMapper
        .getList(new SpaceMembershipParam().setSpaceId((long) spaceId));
    SpaceMembershipModel target = members.stream()
        .filter(m -> m.getUserId() != null && m.getUserId() == targetUserId)
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    checkManagePermission(members);
    if (target.getRole() == SpaceRoleType.OWNER && role != SpaceRoleType.OWNER
        && members.stream().filter(m -> m.getRole() == SpaceRoleType.OWNER).count() <= 1) {
      BizException.throwException("最后一位空间拥有者不可被降级");
    }
    userSpaceRepository.update(new UserSpaceRepositoryModel()
        .setUserId(targetUserId).setSpaceId(spaceId).setRole(role)
        .setUpdatedUserId(SecurityContext.getUserId()));
    spaceCache.evictMembership(target.getUserUid(), spaceUid);
  }

  /**
   * 移除成员（全局 admin 或空间 owner；最后一位 owner 不可移除）
   *
   * <p>
   * 移除后只需失效成员资格缓存（事务提交后执行）：被移出者的下一次 HTTP 请求随即拿到 401
   * （body code 403），前端据此登出。不再主动推送通知——被移出者若正挂着不动，
   * 要到下一次请求才会发现。这是为了简化有意接受的取舍。
   */

  @Transactional(rollbackFor = Exception.class)
  public void removeMember(Long targetUserId) {
    Long spaceId = spaceRepository.requireSpaceId(SpaceContext.requireSpaceUid());
    String spaceUid = SpaceContext.requireSpaceUid();
    List<SpaceMembershipModel> members = spaceMembershipMapper
        .getList(new SpaceMembershipParam().setSpaceId((long) spaceId));
    SpaceMembershipModel target = members.stream()
        .filter(m -> m.getUserId() != null && m.getUserId().equals(targetUserId))
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    checkManagePermission(members);
    if (target.getRole() == SpaceRoleType.OWNER
        && members.stream().filter(m -> m.getRole() == SpaceRoleType.OWNER).count() <= 1) {
      BizException.throwException("最后一位空间拥有者不可被移除");
    }
    userSpaceRepository.delete(targetUserId, spaceId);
    String removedUid = target.getUserUid();
    // 只失效缓存，不推送：缓存失效是让该用户后续请求开始返回 401 的唯一开关，
    // 删掉它被移出者会带着缓存里仍为 true 的成员资格继续完整访问该空间。
    TxUtil.runAfterCommit(() -> spaceCache.evictMembership(removedUid, spaceUid));
  }

  private void checkManagePermission(List<SpaceMembershipModel> members) {
    if (SecurityContext.isAdmin()) {
      return;
    }
    Long operatorId = SecurityContext.getUserId();
    boolean isOwner = members.stream()
        .anyMatch(m -> m.getUserId() != null && m.getUserId().longValue() == operatorId
            && m.getRole() == SpaceRoleType.OWNER);
    if (!isOwner) {
      BizException.throwException("无权管理空间成员");
    }
  }
}
