package com.hallo.api.system.space.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.constants.SystemConfigDefault;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.system.space.dto.request.SystemSpaceCreateRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceTransferRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceUpdateRequest;
import com.hallo.api.system.space.dto.response.SystemSpaceMemberResponse;
import com.hallo.api.system.space.dto.response.SystemSpaceResponse;
import com.hallo.api.system.space.mapper.SystemSpaceMapper;
import com.hallo.api.system.space.mapper.model.SystemSpaceMemberModel;
import com.hallo.api.system.space.mapper.parameter.SystemSpaceMemberParam;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;

/**
 * 空间后台管理：仅全局 admin 可调用。展示全量 space（图标/uuid/名称/人数/配额/
 * 文件占用/表占用估算/描述/锁定），编辑基本信息与成员。
 *
 * <p>
 * 只依赖 shared 仓储与 fw 基础设施，不引用其它业务层的类。
 */
@Service
@RequiredArgsConstructor
public class SystemSpaceService {

  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final UserRepository userRepository;
  private final SpaceCache spaceCache;
  private final SystemSpaceMapper systemSpaceMapper;
  private final SystemConfigRepository systemConfigRepository;

  // 空间列表（全量，按名称搜索）
  public List<SystemSpaceResponse> getSpaceList(String name) {
    SecurityContext.requireAdmin();
    SpaceRepositoryParam param = new SpaceRepositoryParam();
    if (!FWString.isNullOrEmpty(name)) {
      param.setNameLike(name.trim());
    }
    List<SpaceRepositoryModel> spaces = spaceRepository.getList(param);
    // 配置在循环外读一次：缓存命中，避免每个空间都解析一遍
    int warnPercent = systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(),
        SystemConfigDefault.SPACE_QUOTA_WARN_PERCENT);
    long defaultQuotaBytes = systemConfigRepository.getValue(
        SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        SystemConfigDefault.SPACE_DEFAULT_QUOTA_BYTES);
    Long operatorId = SecurityContext.getUserId();
    List<SystemSpaceResponse> result = new ArrayList<>(spaces.size());
    for (SpaceRepositoryModel space : spaces) {
      int memberCount = systemSpaceMapper.countMembers(space.getId());
      SpaceRoleType myRole = null;
      if (operatorId != null) {
        UserSpaceRepositoryModel mine = userSpaceRepository
            .getList(new UserSpaceRepositoryParam()
                .setUserId(operatorId).setSpaceId(space.getId()))
            .stream().findFirst().orElse(null);
        if (mine != null) {
          myRole = mine.getRole();
        }
      }
      long usedFileBytes = space.getUsedFileBytes() == null ? 0L : space.getUsedFileBytes();
      long usedDbBytes = space.getUsedDbBytes() == null ? 0L : space.getUsedDbBytes();
      long usedBytes = usedFileBytes + usedDbBytes;
      // 单空间配额为空（或非正数）时按全局默认配额计算，与创建空间时的兜底口径一致
      long quotaBytes = space.getQuotaBytes() != null && space.getQuotaBytes() > 0
          ? space.getQuotaBytes()
          : defaultQuotaBytes;
      Integer usagePercent = quotaBytes > 0
          ? (int) Math.round(usedBytes * 100.0 / quotaBytes)
          : null;
      result.add(new SystemSpaceResponse()
          .setSpaceId(space.getId())
          .setSpaceUid(space.getUid())
          .setName(space.getName())
          .setAvatar(space.getAvatar())
          .setDescription(space.getDescription())
          .setQuotaBytes(space.getQuotaBytes())
          .setUsedFileBytes(usedFileBytes)
          .setUsedDbBytes(usedDbBytes)
          .setUsagePercent(usagePercent)
          .setQuotaWarning(usagePercent != null && usagePercent >= warnPercent)
          .setLocked(Boolean.TRUE.equals(space.getLocked()))
          .setMemberCount(memberCount)
          .setMyRole(myRole));
    }
    result.sort(Comparator.comparing(SystemSpaceResponse::getSpaceUid));
    return result;
  }

  // 后台新建空间：创建者即 owner
  @Transactional(rollbackFor = Exception.class)
  public SystemSpaceResponse createSpace(SystemSpaceCreateRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getName())) {
      BizException.throwException("空间名称不能为空");
    }
    Long operatorId = SecurityContext.getUserId();
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setUid(UUID.randomUUID().toString());
    space.setName(request.getName().trim());
    space.setAvatar(request.getAvatar());
    space.setDescription(request.getDescription());
    // 未指定配额时直接落全局默认值（与 SystemConfigKey 默认口径一致），后续改全局配置不影响已建空间
    space.setQuotaBytes(request.getQuotaBytes() != null ? request.getQuotaBytes()
        : systemConfigRepository.getValue(SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
            SystemConfigDefault.SPACE_DEFAULT_QUOTA_BYTES));
    space.setCreatedUserId(operatorId);
    space.setUpdatedUserId(operatorId);
    Long spaceId = spaceRepository.insert(space);
    userSpaceRepository.insert(new UserSpaceRepositoryModel()
        .setUserId(operatorId).setSpaceId(spaceId).setRole(SpaceRoleType.OWNER)
        .setCreatedUserId(operatorId).setUpdatedUserId(operatorId));
    return getSpaceList("").stream()
        .filter(s -> s.getSpaceId().equals(spaceId))
        .findFirst().orElse(null);
  }

  // 更新基本信息（含配额、锁定）：先全量查，再全量更新
  @Transactional(rollbackFor = Exception.class)
  public void updateSpace(SystemSpaceUpdateRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    SpaceRepositoryModel space = spaceRepository.getSpace(request.getSpaceUid());
    if (space == null || space.getId() == null) {
      BizException.throwException("空间不存在:{}", request.getSpaceUid());
    }
    if (!FWString.isNullOrEmpty(request.getName())) {
      space.setName(request.getName().trim());
    }
    if (request.getAvatar() != null) {
      space.setAvatar(request.getAvatar());
    }
    if (request.getDescription() != null) {
      space.setDescription(request.getDescription());
    }
    if (request.getQuotaBytes() != null) {
      space.setQuotaBytes(request.getQuotaBytes());
    }
    if (request.getLocked() != null) {
      space.setLocked(request.getLocked());
    }
    space.setUpdatedUserId(SecurityContext.getUserId());
    spaceRepository.update(space);
    spaceCache.evictSpace(request.getSpaceUid());
  }

  // 空间成员一览（仅当前空间）
  public List<SystemSpaceMemberResponse> listMembers(String spaceUid) {
    SecurityContext.requireAdmin();
    Long spaceId = requireSpaceId(spaceUid);
    return systemSpaceMapper.getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId)).stream()
        .map(m -> new SystemSpaceMemberResponse()
            .setUserId(m.getUserId())
            .setUserUid(m.getUserUid())
            .setAccount(m.getAccount())
            .setNickname(m.getNickname())
            .setAvatar(m.getAvatar())
            .setRole(m.getRole()))
        .toList();
  }

  // 追加成员：默认 MEMBER，之后可用角色下拉调整
  @Transactional(rollbackFor = Exception.class)
  public void addMember(SystemSpaceMemberRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    Long spaceId = requireSpaceId(request.getSpaceUid());
    if (FWString.isNullOrEmpty(request.getUserUid())) {
      BizException.throwException("用户标识不能为空");
    }
    UserRepositoryModel target = userRepository.getUserByUid(request.getUserUid().trim());
    if (target == null || target.getId() == null) {
      BizException.throwException("用户不存在");
    }
    if (userSpaceRepository.hasMember(target.getId(), spaceId)) {
      BizException.throwException("用户已是该空间成员");
    }
    Long operatorId = SecurityContext.getUserId();
    userSpaceRepository.insert(new UserSpaceRepositoryModel()
        .setUserId(target.getId()).setSpaceId(spaceId).setRole(SpaceRoleType.MEMBER)
        .setCreatedUserId(operatorId).setUpdatedUserId(operatorId));
    spaceCache.evictMembership(target.getUid(), request.getSpaceUid());
  }

  // 调整成员角色（最后一位 owner 不可降级）
  @Transactional(rollbackFor = Exception.class)
  public void updateMemberRole(SystemSpaceMemberRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid()) || request.getRole() == null) {
      BizException.throwException("参数不完整");
    }
    Long spaceId = requireSpaceId(request.getSpaceUid());
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    SystemSpaceMemberModel target = members.stream()
        .filter(m -> matchesTarget(m, request))
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    if (target.getRole() == SpaceRoleType.OWNER && request.getRole() != SpaceRoleType.OWNER
        && members.stream().filter(m -> m.getRole() == SpaceRoleType.OWNER).count() <= 1) {
      BizException.throwException("最后一位空间拥有者不可被降级");
    }
    userSpaceRepository.update(new UserSpaceRepositoryModel()
        .setUserId(target.getUserId()).setSpaceId(spaceId).setRole(request.getRole())
        .setUpdatedUserId(SecurityContext.getUserId()));
    spaceCache.evictMembership(target.getUserUid(), request.getSpaceUid());
  }

  // 转让空间拥有者：目标升为 OWNER，原 owner 降为 ADMIN
  @Transactional(rollbackFor = Exception.class)
  public void transferOwner(SystemSpaceTransferRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())
        || FWString.isNullOrEmpty(request.getFromUserUid())
        || FWString.isNullOrEmpty(request.getToUserUid())) {
      BizException.throwException("参数不完整");
    }
    if (request.getFromUserUid().equals(request.getToUserUid())) {
      BizException.throwException("不能转让给自己");
    }
    Long spaceId = requireSpaceId(request.getSpaceUid());
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    SystemSpaceMemberModel from = members.stream()
        .filter(m -> request.getFromUserUid().equals(m.getUserUid()))
        .findFirst().orElse(null);
    SystemSpaceMemberModel to = members.stream()
        .filter(m -> request.getToUserUid().equals(m.getUserUid()))
        .findFirst().orElse(null);
    if (from == null) {
      BizException.throwException("转让方不是该空间成员");
    }
    if (to == null) {
      BizException.throwException("目标用户不是该空间成员");
    }
    if (from.getRole() != SpaceRoleType.OWNER) {
      BizException.throwException("转让方不是空间拥有者");
    }
    if (to.getRole() == SpaceRoleType.OWNER) {
      BizException.throwException("目标用户已是空间拥有者");
    }
    Long operatorId = SecurityContext.getUserId();
    // 目标升为拥有者
    userSpaceRepository.update(new UserSpaceRepositoryModel()
        .setUserId(to.getUserId()).setSpaceId(spaceId).setRole(SpaceRoleType.OWNER)
        .setUpdatedUserId(operatorId));
    // 原拥有者降为管理员
    userSpaceRepository.update(new UserSpaceRepositoryModel()
        .setUserId(from.getUserId()).setSpaceId(spaceId).setRole(SpaceRoleType.ADMIN)
        .setUpdatedUserId(operatorId));
    spaceCache.evictMembership(from.getUserUid(), request.getSpaceUid());
    spaceCache.evictMembership(to.getUserUid(), request.getSpaceUid());
  }

  // 踢出成员（最后一位 owner 不可移除）
  @Transactional(rollbackFor = Exception.class)
  public void removeMember(SystemSpaceMemberRequest request) {
    SecurityContext.requireAdmin();
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    Long spaceId = requireSpaceId(request.getSpaceUid());
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    SystemSpaceMemberModel target = members.stream()
        .filter(m -> matchesTarget(m, request))
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    if (target.getRole() == SpaceRoleType.OWNER
        && members.stream().filter(m -> m.getRole() == SpaceRoleType.OWNER).count() <= 1) {
      BizException.throwException("最后一位空间拥有者不可被移除");
    }
    userSpaceRepository.delete(target.getUserId(), spaceId);
    spaceCache.evictMembership(target.getUserUid(), request.getSpaceUid());
  }

  // 追加成员候选：按账号/姓名搜索全局用户（排除已在该空间的）
  public List<SystemSpaceMemberResponse> searchCandidates(String spaceUid, String keyword) {
    SecurityContext.requireAdmin();
    Long spaceId = requireSpaceId(spaceUid);
    UserRepositoryParam param = new UserRepositoryParam();
    if (!FWString.isNullOrEmpty(keyword)) {
      param.setKeyword(keyword.trim());
    }
    List<UserRepositoryModel> users = userRepository.getUserList(param);
    List<SystemSpaceMemberResponse> result = new ArrayList<>();
    for (UserRepositoryModel u : users) {
      if (userSpaceRepository.hasMember(u.getId(), spaceId)) {
        continue;
      }
      result.add(new SystemSpaceMemberResponse()
          .setUserId(u.getId())
          .setUserUid(u.getUid())
          .setAccount(u.getAccount())
          .setNickname(u.getNickname())
          .setAvatar(u.getAvatar())
          .setRole(null));
      // 追加框只展示前 N 个：全量倒进来下拉框不可用，更多请用关键词精确搜索
      if (result.size() >= 50) {
        break;
      }
    }
    return result;
  }

  private Long requireSpaceId(String spaceUid) {
    // 走缓存：requireSpace  miss 时回源 DB，不存在抛错语义与直查一致
    return spaceCache.requireSpace(spaceUid).getId();
  }

  private static boolean matchesTarget(SystemSpaceMemberModel m, SystemSpaceMemberRequest request) {
    return m.getUserUid() != null && m.getUserUid().equals(request.getUserUid());
  }
}
