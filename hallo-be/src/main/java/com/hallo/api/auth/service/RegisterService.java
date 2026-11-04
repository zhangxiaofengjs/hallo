package com.hallo.api.auth.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.auth.dto.request.RegisterRequest;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.bot.HalloBotMessageSender;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegisterService {
  private final UserRepository userRepository;
  private final SystemConfigRepository systemConfigRepository;
  private final PasswordEncoder passwordEncoder;
  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final UserFriendRepository userFriendRepository;
  private final HalloBotMessageSender halloBotMessageSender;
  private final UserCache userCache;

  /**
   * 用户自注册
   * 
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void register(RegisterRequest request) {
    if (!isRegisterAllowed()) {
      BizException.throwException("注册权限已关闭");
    }

    UserRepositoryModel user = userRepository.getUserByAccount(request.getAccount());
    if (user != null) {
      BizException.throwException("账号已存在");
    }

    UserRepositoryModel newUser = new UserRepositoryModel();
    newUser.setAccount(request.getAccount().trim());
    newUser.setNickname(request.getNickname().trim());
    newUser.setPassword(passwordEncoder.encode(request.getPassword()));
    newUser.setMail(request.getMail().trim());
    newUser.setStatus(UserStatus.OFFLINE);
    newUser.setRole(UserRoleType.USER);
    newUser.setCreatedUserId(0L);
    newUser.setUpdatedUserId(0L);

    userRepository.add(newUser);

    // 邀请码必填：加入对应空间（普通成员），并完成机器人好友与管理员通知
    joinSpaceByInviteCode(newUser, request.getSpaceInviteCode().trim());
  }

  /**
   * 通过空间邀请码把新用户加入空间：
   * <ul>
   * <li>校验邀请码存在、未过期、空间未锁定；</li>
   * <li>写入 t_user_space，角色固定为普通成员；</li>
   * <li>把 HalloBot 加为新用户联系人；</li>
   * <li>以 HalloBot 私聊通知空间拥有者与全部管理员。</li>
   * </ul>
   */
  private void joinSpaceByInviteCode(UserRepositoryModel newUser, String inviteCode) {
    SpaceRepositoryModel space = spaceRepository.getSpaceByInviteCode(inviteCode);
    if (space == null || space.getId() == null) {
      BizException.throwException("空间邀请码无效");
    }
    if (space.getInviteExpiresTime() != null
        && space.getInviteExpiresTime().isBefore(LocalDateTime.now())) {
      BizException.throwException("空间邀请码已过期");
    }
    if (Boolean.TRUE.equals(space.getLocked())) {
      BizException.throwException("空间已锁定，无法加入");
    }

    userSpaceRepository.insert(new UserSpaceRepositoryModel()
        .setUserId(newUser.getId())
        .setSpaceId(space.getId())
        .setRole(SpaceRoleType.MEMBER)
        .setCreatedUserId(newUser.getId())
        .setUpdatedUserId(newUser.getId()));

    SpaceScope scope = new SpaceScope(space.getId(), space.getUid());
    addBotAsFriend(newUser, scope);
    notifySpaceAdmins(space, newUser, scope);
  }

  /** 注册加入空间后默认把机器人加为联系人（双向，按空间隔离）。 */
  private void addBotAsFriend(UserRepositoryModel newUser, SpaceScope scope) {
    try {
      User bot = userCache.getHalloBot();
      if (bot == null || bot.getId() == null) {
        log.warn("系统机器人未初始化，跳过默认好友添加: userId={}", newUser.getId());
        return;
      }
      userFriendRepository.add(newUser.getId(), bot.getId(), scope.spaceId());
      userFriendRepository.add(bot.getId(), newUser.getId(), scope.spaceId());
    } catch (Exception e) {
      // 好友关系失败不应阻断注册；记录日志便于排查
      log.warn("注册后添加机器人好友失败: userId={}, spaceId={}, err={}", newUser.getId(),
          scope.spaceId(), e.getMessage());
    }
  }

  /** 以机器人私聊通知空间拥有者和所有管理员：消息按空间隔离，需在目标空间上下文中发送。 */
  private void notifySpaceAdmins(SpaceRepositoryModel space, UserRepositoryModel newUser,
      SpaceScope scope) {
    List<UserSpaceRepositoryModel> members = userSpaceRepository
        .getList(new UserSpaceRepositoryParam().setSpaceId(space.getId()));
    String markdown = "**新成员加入空间**\n\n---\n\n"
        + "「" + displayName(newUser) + "」已通过邀请码加入空间「" + space.getName() + "」。";
    SpaceContext.runWith(scope, () -> {
      for (UserSpaceRepositoryModel member : members) {
        if (member.getUserId() == null
            || (member.getRole() != SpaceRoleType.OWNER && member.getRole() != SpaceRoleType.ADMIN)) {
          continue;
        }
        try {
          halloBotMessageSender.send(UserType.USER, member.getUserId(), markdown);
        } catch (Exception e) {
          log.warn("空间新成员通知失败: spaceUid={}, userId={}, err={}", space.getUid(),
              member.getUserId(), e.getMessage());
        }
      }
    });
  }

  private static String displayName(UserRepositoryModel user) {
    if (!FWString.isNullOrEmpty(user.getNickname())) {
      return user.getNickname();
    }
    return user.getAccount();
  }

  /**
   * 检查是否允许用户自注册
   * 
   * @return
   */
  public boolean isRegisterAllowed() {
    return systemConfigRepository.getValue(SystemConfigKey.REGISTER_ALLOW.getKey(), false);
  }
}
