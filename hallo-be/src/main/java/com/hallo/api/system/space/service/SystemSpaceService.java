package com.hallo.api.system.space.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.constants.SystemConfigDefault;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.components.ws.WsMessageSender;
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
import com.hallo.api.system.space.dto.request.SystemSpaceInviteCodeRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceTransferRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceUpdateRequest;
import com.hallo.api.system.space.dto.response.SystemSpaceMemberResponse;
import com.hallo.api.system.space.dto.response.SystemSpaceResponse;
import com.hallo.api.system.space.mapper.SystemSpaceMapper;
import com.hallo.api.system.space.mapper.model.SystemSpaceMemberModel;
import com.hallo.api.system.space.mapper.parameter.SystemSpaceMemberParam;
import com.hallo.fw.config.websocket.SpaceTarget;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWString;
import com.hallo.fw.util.TxUtil;

import lombok.RequiredArgsConstructor;

/**
 * 空间管理：全局 admin 管全量空间（列表/新建/配额/锁定/成员），空间管理员或拥有者
 * 只能编辑自己所在空间的基本信息与成员。
 *
 * <p>
 * 只依赖 shared 仓储与 fw 基础设施，不引用其它业务层的类。
 */
@Service
@RequiredArgsConstructor
public class SystemSpaceService {

  /** 邀请码字符集：去掉 0/O、1/I 等易混淆字符，便于口头/手工输入 */
  private static final char[] INVITE_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
      .toCharArray();
  private static final int INVITE_CODE_LENGTH = 6;
  private static final SecureRandom INVITE_CODE_RANDOM = new SecureRandom();

  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final UserRepository userRepository;
  private final SpaceCache spaceCache;
  private final SystemSpaceMapper systemSpaceMapper;
  private final SystemConfigRepository systemConfigRepository;
  private final WsMessageSender wsMessageSender;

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
      result.add(buildSpaceResponse(space, warnPercent, defaultQuotaBytes,
          systemSpaceMapper.countMembers(space.getId()),
          findRole(operatorId, space.getId())));
    }
    result.sort(Comparator.comparing(SystemSpaceResponse::getSpaceUid));
    return result;
  }

  /**
   * 空间设置弹窗打开时拉取单个空间的完整信息：基本信息 + 配额 + 用量。
   *
   * <p>
   * 全局 admin 或该空间的管理员/拥有者可读。
   */
  public SystemSpaceResponse getSpaceDetail(String spaceUid) {
    SpaceRepositoryModel space = requireSystemOrSpaceAdmin(spaceUid);
    int warnPercent = systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(),
        SystemConfigDefault.SPACE_QUOTA_WARN_PERCENT);
    long defaultQuotaBytes = systemConfigRepository.getValue(
        SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        SystemConfigDefault.SPACE_DEFAULT_QUOTA_BYTES);
    return buildSpaceResponse(space, warnPercent, defaultQuotaBytes,
        systemSpaceMapper.countMembers(space.getId()),
        findRole(SecurityContext.getUserId(), space.getId()));
  }

  private SystemSpaceResponse buildSpaceResponse(SpaceRepositoryModel space, int warnPercent,
      long defaultQuotaBytes, int memberCount, SpaceRoleType myRole) {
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
    return new SystemSpaceResponse()
        .setSpaceId(space.getId())
        .setSpaceUid(space.getUid())
        .setName(space.getName())
        .setAvatar(space.getAvatar())
        .setDescription(space.getDescription())
        .setQuotaBytes(space.getQuotaBytes())
        .setEffectiveQuotaBytes(quotaBytes)
        .setUsedBytes(usedBytes)
        .setUsedFileBytes(usedFileBytes)
        .setUsedDbBytes(usedDbBytes)
        .setUsagePercent(usagePercent)
        .setQuotaWarning(usagePercent != null && usagePercent >= warnPercent)
        .setLocked(Boolean.TRUE.equals(space.getLocked()))
        .setInviteCode(space.getInviteCode())
        .setInviteExpiresTime(space.getInviteExpiresTime())
        .setMemberCount(memberCount)
        .setMyRole(myRole);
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
    // 系统机器人默认加入每个空间（普通成员）：否则成员搜索/加好友列表里看不到它，无法手动添加
    UserRepositoryModel bot = userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    if (bot != null && bot.getId() != null && !bot.getId().equals(operatorId)) {
      userSpaceRepository.insert(new UserSpaceRepositoryModel()
          .setUserId(bot.getId()).setSpaceId(spaceId).setRole(SpaceRoleType.MEMBER)
          .setCreatedUserId(operatorId).setUpdatedUserId(operatorId));
    }
    return getSpaceList("").stream()
        .filter(s -> s.getSpaceId().equals(spaceId))
        .findFirst().orElse(null);
  }

  // 更新基本信息（含配额、锁定）：先全量查，再全量更新
  @Transactional(rollbackFor = Exception.class)
  public void updateSpace(SystemSpaceUpdateRequest request) {
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    Long spaceId = requireSystemOrSpaceAdmin(request.getSpaceUid()).getId();
    SpaceRepositoryModel space = spaceRepository.getSpace(request.getSpaceUid());
    if (space == null || space.getId() == null) {
      BizException.throwException("空间不存在:{}", request.getSpaceUid());
    }
    // 配额与锁定是平台级字段，只有全局 admin 能改；空间管理员即使传了也忽略
    boolean globalAdmin = SecurityContext.isAdmin();
    boolean basicChanged = false;
    if (!FWString.isNullOrEmpty(request.getName())) {
      space.setName(request.getName().trim());
      basicChanged = true;
    }
    if (request.getAvatar() != null) {
      space.setAvatar(request.getAvatar());
      basicChanged = true;
    }
    if (request.getDescription() != null) {
      space.setDescription(request.getDescription());
      basicChanged = true;
    }

    // 只有系统管理员可以更改配额和锁定状态
    if (globalAdmin && request.getQuotaBytes() != null) {
      space.setQuotaBytes(request.getQuotaBytes());
    }
    if (globalAdmin && request.getLocked() != null) {
      space.setLocked(request.getLocked());
    }

    space.setUpdatedUserId(SecurityContext.getUserId());
    spaceRepository.update(space);
    spaceCache.evictSpace(request.getSpaceUid());
    // 名称/图标/描述变更广播给全体成员（含当前停在其它空间的端）
    if (basicChanged) {
      broadcastSpaceUpdated(spaceId, space);
    }
  }

  /**
   * 生成（或重新生成）空间邀请码：注册时填写该邀请码即可自动加入本空间并成为普通成员。
   *
   * <p>
   * 全局 admin、空间管理员/拥有者都可生成，前后台共用。
   *
   * @param request 空间标识与可选有效期天数（默认 7 天，限制在 1~365 天）
   * @return 更新后的空间详情（含邀请码与有效期）
   */
  @Transactional(rollbackFor = Exception.class)
  public SystemSpaceResponse generateInviteCode(SystemSpaceInviteCodeRequest request) {
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    SpaceRepositoryModel space = requireSystemOrSpaceAdmin(request.getSpaceUid());
    int expiresInDays = request.getExpiresInDays() == null ? 7 : request.getExpiresInDays();
    expiresInDays = Math.max(1, Math.min(365, expiresInDays));
    space.setInviteCode(generateUniqueInviteCode());
    space.setInviteExpiresTime(LocalDateTime.now().plusDays(expiresInDays));
    space.setUpdatedUserId(SecurityContext.getUserId());
    spaceRepository.update(space);
    spaceCache.evictSpace(request.getSpaceUid());
    return getSpaceDetail(request.getSpaceUid());
  }

  /** 生成一个未被占用的邀请码；极小概率碰撞时重试。 */
  private String generateUniqueInviteCode() {
    for (int attempt = 0; attempt < 5; attempt++) {
      StringBuilder code = new StringBuilder(INVITE_CODE_LENGTH);
      for (int i = 0; i < INVITE_CODE_LENGTH; i++) {
        code.append(INVITE_CODE_ALPHABET[INVITE_CODE_RANDOM.nextInt(INVITE_CODE_ALPHABET.length)]);
      }
      if (spaceRepository.getSpaceByInviteCode(code.toString()) == null) {
        return code.toString();
      }
    }
    return BizException.throwException("邀请码生成失败，请重试");
  }

  // 空间成员一览（仅当前空间）
  public List<SystemSpaceMemberResponse> listMembers(String spaceUid) {
    Long spaceId = requireSystemOrSpaceAdmin(spaceUid).getId();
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
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    Long spaceId = requireSystemOrSpaceAdmin(request.getSpaceUid()).getId();
    UserRepositoryModel target = resolveTargetUser(request);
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
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid()) || request.getRole() == null) {
      BizException.throwException("参数不完整");
    }
    Long spaceId = requireSystemOrSpaceAdmin(request.getSpaceUid()).getId();
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    SystemSpaceMemberModel target = members.stream()
        .filter(m -> matchesTarget(m, request))
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    // 空间管理员不能碰拥有者，也不能把成员提成拥有者（所有权变更只走转让接口）
    if (!SecurityContext.isAdmin()) {
      if (target.getRole() == SpaceRoleType.OWNER) {
        BizException.throwException("无权修改空间拥有者");
      }
      if (request.getRole() == SpaceRoleType.OWNER) {
        BizException.throwException("请通过转让拥有者变更空间所有者");
      }
      // 任命/解除管理员仅空间拥有者可操作；普通空间管理员只能管理普通成员
      boolean touchesAdmin = target.getRole() == SpaceRoleType.ADMIN
          || request.getRole() == SpaceRoleType.ADMIN;
      if (touchesAdmin && findRole(SecurityContext.getUserId(), spaceId) != SpaceRoleType.OWNER) {
        BizException.throwException("仅空间拥有者可以任命或解除管理员");
      }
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
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())
        || FWString.isNullOrEmpty(request.getFromUserUid())
        || FWString.isNullOrEmpty(request.getToUserUid())) {
      BizException.throwException("参数不完整");
    }
    if (request.getFromUserUid().equals(request.getToUserUid())) {
      BizException.throwException("不能转让给自己");
    }
    Long spaceId = requireSystemOrSpaceAdmin(request.getSpaceUid()).getId();
    // 空间侧只有拥有者能转让；全局 admin 不受限
    if (!SecurityContext.isAdmin()
        && findRole(SecurityContext.getUserId(), spaceId) != SpaceRoleType.OWNER) {
      BizException.throwException("只有空间拥有者可以转让");
    }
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
    if (request == null || FWString.isNullOrEmpty(request.getSpaceUid())) {
      BizException.throwException("空间标识不能为空");
    }
    Long spaceId = requireSystemOrSpaceAdmin(request.getSpaceUid()).getId();
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    SystemSpaceMemberModel target = members.stream()
        .filter(m -> matchesTarget(m, request))
        .findFirst().orElse(null);
    if (target == null) {
      BizException.throwException("用户不是该空间成员");
    }
    // 空间管理员不能移除拥有者，也不能移除其他管理员（管理员任免仅空间拥有者）
    if (!SecurityContext.isAdmin()) {
      if (target.getRole() == SpaceRoleType.OWNER) {
        BizException.throwException("无权移除空间拥有者");
      }
      if (target.getRole() == SpaceRoleType.ADMIN
          && findRole(SecurityContext.getUserId(), spaceId) != SpaceRoleType.OWNER) {
        BizException.throwException("仅空间拥有者可以移除管理员");
      }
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
    Long spaceId = spaceCache.requireSpace(spaceUid).getId();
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

  /**
   * 解析要添加的用户：后台上送 userUid；前台直接上送账号/邮箱，这里做<b>完全匹配</b>。
   * 查无此人时抛错，错误文案直接展示给前端。
   */
  private UserRepositoryModel resolveTargetUser(SystemSpaceMemberRequest request) {
    UserRepositoryModel target;
    if (!FWString.isNullOrEmpty(request.getUserUid())) {
      target = userRepository.getUserByUid(request.getUserUid().trim());
    } else if (!FWString.isNullOrEmpty(request.getKeyword())) {
      target = findUserExactly(request.getKeyword().trim());
    } else {
      BizException.throwException("用户标识不能为空");
      return null;
    }
    if (target == null || target.getId() == null) {
      BizException.throwException("用户不存在");
    }
    return target;
  }

  /** 账号优先、其次邮箱，均为等值匹配 */
  private UserRepositoryModel findUserExactly(String keyword) {
    List<UserRepositoryModel> byAccount = userRepository
        .getUserList(new UserRepositoryParam().setAccount(keyword));
    if (!byAccount.isEmpty()) {
      return byAccount.get(0);
    }
    List<UserRepositoryModel> byMail = userRepository
        .getUserList(new UserRepositoryParam().setMail(keyword));
    return byMail.isEmpty() ? null : byMail.get(0);
  }

  /**
   * 空间管理入口的权限校验：全局 admin 放行，否则要求操作者是该空间的管理员或拥有者。
   *
   * @return 该 spaceUid 对应的空间（走缓存，不存在抛错）
   */
  private SpaceRepositoryModel requireSystemOrSpaceAdmin(String spaceUid) {
    SpaceRepositoryModel space = spaceCache.requireSpace(spaceUid);
    if (SecurityContext.isAdmin()) {
      return space;
    }
    SpaceRoleType role = findRole(SecurityContext.getUserId(), space.getId());
    if (role != SpaceRoleType.ADMIN && role != SpaceRoleType.OWNER) {
      BizException.throwException("无权操作，仅空间管理员可访问");
    }
    return space;
  }

  private SpaceRoleType findRole(Long userId, Long spaceId) {
    if (userId == null || spaceId == null) {
      return null;
    }
    return userSpaceRepository
        .getList(new UserSpaceRepositoryParam().setUserId(userId).setSpaceId(spaceId))
        .stream().map(UserSpaceRepositoryModel::getRole).findFirst().orElse(null);
  }

  /**
   * 空间基本信息变更广播：空间名称/图标出现在切换器上，成员可能正停在别的空间，
   * 因此发给全体成员的全部端（不按当前空间过滤）。
   */
  private void broadcastSpaceUpdated(Long spaceId, SpaceRepositoryModel space) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.SPACE_UPDATED.name());
    payload.put("spaceUid", space.getUid());
    payload.put("name", space.getName());
    payload.put("avatar", space.getAvatar());
    payload.put("description", space.getDescription());
    List<SystemSpaceMemberModel> members = systemSpaceMapper
        .getMembers(new SystemSpaceMemberParam().setSpaceId(spaceId));
    TxUtil.runAfterCommit(() -> {
      for (SystemSpaceMemberModel member : members) {
        wsMessageSender.sendUserEvent(member.getUserUid(), SpaceTarget.ALL, payload);
      }
    });
  }

  private static boolean matchesTarget(SystemSpaceMemberModel m, SystemSpaceMemberRequest request) {
    return m.getUserUid() != null && m.getUserUid().equals(request.getUserUid());
  }
}
