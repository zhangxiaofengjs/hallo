package com.hallo.api.system.user.service;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.constants.PasswordPolicy;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.system.user.dto.request.UpdateUseRequest;
import com.hallo.api.system.user.dto.response.SystemUserResponse;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWPinyinUtil;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SystemUserService {

  private final UserRepository userRepository;

  private final PasswordEncoder passwordEncoder;

  private final UserGroupRepository userGroupRepository;

  private final UserFriendRepository userFriendRepository;

  private final WsMessageSender wsMessageSender;

  private final UserCache userCache;

  private final SpaceRepository spaceRepository;

  private final UserSpaceRepository userSpaceRepository;

  // 取得所有用户
  public List<SystemUserResponse> getUserList(String nickname) {
    SecurityContext.requireAdmin();
    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setNickname(nickname);
    List<UserRepositoryModel> userList = userRepository.getUserList(parameter);
    List<SystemUserResponse> targetList = userList.stream()
        .map(source -> {
          SystemUserResponse target = new SystemUserResponse();
          BeanUtils.copyProperties(source, target);
          // JVM 缓存覆写在线状态（已注销用户保留注销状态）
          target.setStatus(source.getStatus() == UserStatus.CANCELED
              ? UserStatus.CANCELED
              : userCache.getStatus(source.getUid()));
          return target;
        })
        .sorted(Comparator.comparing(SystemUserResponse::getAccount))
        .collect(Collectors.toList());
    return targetList;
  }

  /**
   * 新增用户：初始密码随机生成并返回明文（供管理员告知用户），可选加入若干空间。
   *
   * @param request
   * @return 生成的初始密码明文
   */
  @Transactional(rollbackFor = Exception.class)
  public String addUser(UpdateUseRequest request) {
    SecurityContext.requireAdmin();
    if (FWString.isNullOrEmpty(request.getAccount())) {
      BizException.throwException("账户不能为空");
    }
    if (FWString.isNullOrEmpty(request.getNickname())) {
      BizException.throwException("姓名不能为空");
    }
    if (!FWString.isNullOrEmpty(request.getMail())) {
      if (!FWString.isEmail(request.getMail())) {
        BizException.throwException("邮箱格式不正确");
      }
    }
    if (request.getRole() == null) {
      BizException.throwException("用户权限不能为空");
    }

    String account = request.getAccount().trim();
    String nickname = request.getNickname().trim();

    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setAccount(account);
    if (!userRepository.getUserList(parameter).isEmpty()) {
      BizException.throwException("账户已存在:{}", account);
    }

    String password;
    if (!FWString.isNullOrEmpty(request.getPassword())) {
      password = request.getPassword().trim();
      if (!PasswordPolicy.isValidRandomPassword(password)) {
        BizException.throwException("初始密码不符合规则（6位小写字母和数字）");
      }
    } else {
      password = PasswordPolicy.generateRandomPassword();
    }
    Long operatorId = SecurityContext.getUserId();
    UserRepositoryModel user = new UserRepositoryModel();
    user.setAccount(account);
    user.setNickname(nickname);
    user.setMail(request.getMail());
    user.setPassword(passwordEncoder.encode(password));
    user.setStatus(UserStatus.OFFLINE);
    user.setRole(request.getRole());
    user.setCreatedUserId(operatorId);
    user.setUpdatedUserId(operatorId);
    user.setNicknameInitial(FWPinyinUtil.getNicknameInitial(nickname));
    user.setNicknameKey(FWPinyinUtil.getNicknameKey(nickname));
    userRepository.add(user);

    // 将新用户加入所选空间（去重）
    if (request.getSpaceUids() != null) {
      for (String spaceUid : new LinkedHashSet<>(request.getSpaceUids())) {
        if (FWString.isNullOrEmpty(spaceUid)) {
          continue;
        }
        Long spaceId = spaceRepository.requireSpaceId(spaceUid);
        userSpaceRepository.insert(new UserSpaceRepositoryModel()
            .setUserId(user.getId()).setSpaceId(spaceId).setRole(SpaceRoleType.MEMBER)
            .setCreatedUserId(operatorId).setUpdatedUserId(operatorId));
      }
    }
    return password;
  }

  /**
   * 更新用户信息
   *
   * @param request
   */
  public void updateUser(UpdateUseRequest request) {
    SecurityContext.requireAdmin();
    if (FWString.isNullOrEmpty(request.getUid())) {
      BizException.throwException("用户标识不能为空");
    }
    if (FWString.isNullOrEmpty(request.getAccount())) {
      BizException.throwException("账户不能为空");
    }
    if (FWString.isNullOrEmpty(request.getNickname())) {
      BizException.throwException("姓名不能为空");
    }
    if (!FWString.isNullOrEmpty(request.getMail())) {
      if (!FWString.isEmail(request.getMail())) {
        BizException.throwException("邮箱格式不正确");
      }
    }
    if (request.getRole() == null) {
      BizException.throwException("用户权限不能为空");
    }
    UserRepositoryModel userDB = userRepository.getUserByUid(request.getUid());
    if (userDB == null) {
      BizException.throwException("指定用户不存在:{}", request.getUid());
    }

    String newAccount = request.getAccount().trim();
    UserRepositoryModel userDto = new UserRepositoryModel();
    if (!newAccount.equals(userDB.getAccount())) {
      UserRepositoryParam parameter = new UserRepositoryParam();
      parameter.setAccount(newAccount);
      if (!FWList.isEmpty(userRepository.getUserList(parameter))) {
        BizException.throwException("账户已存在:{}", newAccount);
      }
      userDto.setAccount(newAccount);
    }
    userDto.setId(userDB.getId());
    String newNickname = request.getNickname().trim();
    userDto.setNickname(newNickname);
    if (!newNickname.equals(userDB.getNickname())) {
      userDto.setNicknameInitial(FWPinyinUtil.getNicknameInitial(newNickname));
      userDto.setNicknameKey(FWPinyinUtil.getNicknameKey(newNickname));
    }
    userDto.setMail(request.getMail().trim());
    userDto.setRole(request.getRole());
    userDto.setUpdatedUserId(SecurityContext.getUserId());
    userRepository.update(userDto);
  }

  /**
   * 重置用户密码：生成随机 6 位密码（小写字母 + 数字）并返回明文
   *
   * @param uid
   * @return 新密码明文
   */
  public String resetPassword(String uid) {
    SecurityContext.requireAdmin();
    if (FWString.isNullOrEmpty(uid)) {
      BizException.throwException("用户标识不能为空");
    }
    UserRepositoryModel user = userRepository.getUserByUid(uid);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", uid);
    }

    String newPassword = PasswordPolicy.generateRandomPassword();
    UserRepositoryModel update = new UserRepositoryModel();
    update.setId(user.getId());
    update.setPassword(passwordEncoder.encode(newPassword));
    update.setUpdatedUserId(SecurityContext.getUserId());
    userRepository.update(update);
    return newPassword;
  }

  /**
   * 注销用户（软删除）：
   * 1) 用户状态置为已注销
   * 2) 退出所有群组（删除用户-群关系）
   * 3) 清理好友关系并通知好友
   * 4) 保留所有历史聊天消息
   */
  @Transactional(rollbackFor = Exception.class)
  public void deleteUser(UserRequest request) {
    SecurityContext.requireAdmin();
    if (request.getUid() == null) {
      BizException.throwException("用户标识不能为空");
    }

    UserRepositoryModel user = userRepository.getUserByUid(request.getUid());
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", request.getUid());
    }
    Long targetUserId = user.getId();
    Long loginUserId = SecurityContext.getUserId();

    if (targetUserId != null && targetUserId.equals(loginUserId)) {
      BizException.throwException("不允许注销当前登录用户");
    }

    if (user.getStatus() == UserStatus.CANCELED) {
      return;
    }
    // 删除前取得好友列表（用于通知好友）
    List<String> friendUids = userFriendRepository.getFriendUids(targetUserId);
    // 更新用户状态
    userRepository.updateStatusById(targetUserId, UserStatus.CANCELED);
    // 注销用户自动解绑群组
    userGroupRepository.delete(null, targetUserId);
    // 清理好友关系（双向）
    userFriendRepository.deleteAllByUser(targetUserId);
    // 通知每个好友：好友已被移除
    for (String friendUid : friendUids) {
      Map<String, String> payload = Map.of("eventType", UserEventType.FRIEND_REMOVED.name(), "friendUid", user.getUid());
      wsMessageSender.sendUserEvent(friendUid, payload);
    }
  }

  /**
   * 恢复已注销用户（状态改回离线，可重新登录；群组/好友关系不恢复）
   *
   * @param request
   */
  public void restoreUser(UserRequest request) {
    SecurityContext.requireAdmin();
    if (request.getUid() == null) {
      BizException.throwException("用户标识不能为空");
    }
    UserRepositoryModel user = userRepository.getUserByUid(request.getUid());
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", request.getUid());
    }
    if (user.getStatus() != UserStatus.CANCELED) {
      BizException.throwException("该用户未注销，无需恢复");
    }
    // 恢复状态为离线
    userRepository.updateStatusById(user.getId(), UserStatus.OFFLINE);
    // 清除缓存，避免返回陈旧的已注销状态
    userCache.clearUserCache(user.getUid());
  }

}
