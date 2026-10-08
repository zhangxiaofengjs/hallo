package com.hallo.api.user.service;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserGroupType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.api.user.dto.GroupMessageInfo;
import com.hallo.api.user.dto.UserMessageInfo;
import com.hallo.api.user.dto.request.UpdateAvatarRequest;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.api.user.mapper.UserFriendMapper;
import com.hallo.api.user.mapper.UserGroupMapper;
import com.hallo.api.user.mapper.UserMessageInfoMapper;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.api.user.mapper.parameter.UserFriendParameter;
import com.hallo.api.user.mapper.parameter.UserGroupParameter;
import com.hallo.api.user.models.UserGroup;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWPath;
import com.hallo.fw.util.FWPinyinUtil;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
  private static final Set<String> AVATAR_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");
  private static final long AVATAR_MAX_SIZE = 5 * 1024 * 1024; // 5MB

  private final UserRepository userRepository;

  private final UserCache userCache;

  private final LocalFileStorageService fileStorageService;

  private final FileConfig fileConfig;

  private final PasswordEncoder passwordEncoder;

  private final UserGroupMapper userGroupMapper;

  private final GroupRepository groupRepository;

  private final UserFriendMapper userFriendMapper;

  private final UserFriendRepository userFriendRepository;

  private final UserMessageInfoMapper userMessageInfoMapper;
  private final GroupMessageInfoMapper groupMessageInfoMapper;
  private final WsMessageSender wsMessageSender;
  private final UserSpaceRepository userSpaceRepository;

  /**
   * 取得当前用户的群组和联系人
   *
   * @param userId
   * @return
   */
  public List<UserGroup> getLoginUserGroups() {
    Long userId = SecurityContext.getUserId();

    List<UserGroup> result = new ArrayList<>();

    // 取得收藏的联系人或者群组
    UserGroup favUserGroup = new UserGroup();
    favUserGroup.setType(UserGroupType.FAVORITE);
    favUserGroup.setUsers(FWList.create());
    result.add(favUserGroup);

    // 取得群组
    UserGroupParameter gp = new UserGroupParameter();
    gp.setUserId(userId);
    gp.setSpaceId(SpaceContext.requireSpaceId());
    List<GroupModel> groups = userGroupMapper.getGroupList(gp);

    UserGroup userGroup = new UserGroup();
    userGroup.setType(UserGroupType.GROUP);
    userGroup.setUsers(FWList.create());
    result.add(userGroup);

    groups.stream().map(g -> User.from(g)).forEach(userGroup.getUsers()::add);

    // 批量查询群组的未读数和最后消息时间
    List<Long> groupIds = groups.stream().map(GroupModel::getId).collect(Collectors.toList());
    Map<Long, GroupMessageInfo> groupInfoMap = new HashMap<>();
    if (!groupIds.isEmpty()) {
      List<GroupMessageInfo> groupInfoList = groupMessageInfoMapper.getGroupMessageInfoList(userId, groupIds,
          SecurityContext.getUserUid(), SpaceContext.requireSpaceId());
      if (groupInfoList != null) {
        for (GroupMessageInfo info : groupInfoList) {
          groupInfoMap.put(info.getGroupId(), info);
        }
      }
    }

    // 设置群组未读数和最后消息时间，并按最后消息时间降序排列
    for (int i = 0; i < userGroup.getUsers().size(); i++) {
      User u = userGroup.getUsers().get(i);
      GroupMessageInfo info = groupInfoMap.get(u.getId());
      u.setUnread(info != null ? info.getUnread() : 0);
      u.setMentionUnread(info != null && info.getMentionUnread() != null ? info.getMentionUnread() : 0);
      u.setAnnouncementUnread(info != null && info.getAnnouncementUnread() != null ? info.getAnnouncementUnread() : 0);
      u.setLastMessageTime(info != null && info.getLastMessageTime() != null
          ? info.getLastMessageTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
          : null);
    }
    userGroup.getUsers()
        .sort(Comparator.comparing(User::getLastMessageTime, Comparator.nullsLast(Comparator.reverseOrder())));

    // 取得联系人
    UserFriendParameter parameter = new UserFriendParameter();
    parameter.setUserId(userId);
    parameter.setSpaceId(SpaceContext.requireSpaceId());
    List<UserModel> users = userFriendMapper.getFriendList(parameter);

    // 批量查询联系人的未读数和最后消息时间
    List<Long> contactIds = users.stream().map(UserModel::getId).collect(Collectors.toList());
    Map<Long, UserMessageInfo> infoMap = new HashMap<>();
    if (!contactIds.isEmpty()) {
      List<UserMessageInfo> infoList = userMessageInfoMapper.getUserMessageInfoList(userId, contactIds,
          SpaceContext.requireSpaceId());
      if (infoList != null) {
        for (UserMessageInfo info : infoList) {
          infoMap.put(info.getContactId(), info);
        }
      }
    }

    UserGroup friendUserGroup = new UserGroup();
    friendUserGroup.setType(UserGroupType.FRIEND);
    friendUserGroup.setUsers(FWList.create());
    result.add(friendUserGroup);

    users.stream().map(c -> {
      User u = User.from(c);
      // JVM 缓存覆写在线状态（不写数据库）
      if (c.getUid() != null) {
        u.setStatus(userCache.getStatus(c.getUid()));
      }
      UserMessageInfo info = infoMap.get(c.getId());
      u.setUnread(info != null ? info.getUnread() : 0);
      u.setLastMessageTime(info != null && info.getLastMessageTime() != null
          ? info.getLastMessageTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
          : null);
      return u;
    }).sorted(Comparator.comparing(User::getLastMessageTime, Comparator.nullsLast(Comparator.reverseOrder())))
        .forEach(friendUserGroup.getUsers()::add);

    return result;
  }

  /**
   * 汇总当前用户在当前空间内各会话的未读数（单聊 + 群聊主会话，不含消息列）
   *
   * <p>
   * spaceId 取自 SpaceContext，须在空间上下文中调用
   */
  public int sumUnreadForUser(Long userId, String userUid) {
    Long spaceId = SpaceContext.requireSpaceId();
    int total = 0;

    UserGroupParameter gp = new UserGroupParameter();
    gp.setUserId(userId);
    gp.setSpaceId(spaceId);
    List<Long> groupIds = userGroupMapper.getGroupList(gp).stream()
        .map(GroupModel::getId).collect(Collectors.toList());
    if (!groupIds.isEmpty()) {
      List<GroupMessageInfo> groupInfos = groupMessageInfoMapper.getGroupMessageInfoList(userId, groupIds,
          userUid, spaceId);
      if (groupInfos != null) {
        for (GroupMessageInfo info : groupInfos) {
          total += info.getUnread() == null ? 0 : info.getUnread();
        }
      }
    }

    UserFriendParameter fp = new UserFriendParameter();
    fp.setUserId(userId);
    fp.setSpaceId(spaceId);
    List<Long> contactIds = userFriendMapper.getFriendList(fp).stream()
        .map(UserModel::getId).collect(Collectors.toList());
    if (!contactIds.isEmpty()) {
      List<UserMessageInfo> userInfos = userMessageInfoMapper.getUserMessageInfoList(userId, contactIds,
          spaceId);
      if (userInfos != null) {
        for (UserMessageInfo info : userInfos) {
          total += info.getUnread() == null ? 0 : info.getUnread();
        }
      }
    }

    return total;
  }

  /**
   * 取得当前登录用户信息
   *
   * @param userId
   * @return
   */
  public User getLoginUser() {
    UserRepositoryModel user = userRepository.getUserById(SecurityContext.getUserId());
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", SecurityContext.getUserId());
    }
    return User.from(user);
  }

  /**
   * 取得用户或组信息
   *
   * @param userId
   * @param request
   * @return
   */
  public User getUser(UserRequest request) {
    if (request.getType() == UserType.USER) {
      UserRepositoryModel user = userRepository.getUserByUid(request.getUid());
      if (user == null) {
        BizException.throwException("指定用户不存在:{}", request.getUid());
      }
      User u = User.from(user);
      // JVM 缓存覆写在线状态（已注销用户保留注销状态）
      u.setStatus(user.getStatus() == UserStatus.CANCELED
          ? UserStatus.CANCELED
          : userCache.getStatus(user.getUid()));
      return u;
    } else if (request.getType() == UserType.GROUP) {
      GroupRepositoryParam groupParameter = new GroupRepositoryParam();
      groupParameter.setUid(request.getUid());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParameter);
      if (groupList.size() == 0) {
        BizException.throwException("指定群组不存在:{}", request.getUid());
      }
      return User.from(groupList.get(0));
    } else {
      return BizException.throwException("指定类型不存在:{}", request.getType());
    }
  }

  /**
   * 取得当前空间的所有用户（排除自身和已注销用户），支持关键词搜索
   */
  public List<User> getAllUsers(String keyword) {
    Long loginUserId = SecurityContext.getUserId();

    // 空间成员（t_user_space 单表）→ 用户 ID 列表
    List<Long> memberIds = userSpaceRepository
        .getList(new UserSpaceRepositoryParam().setSpaceId(SpaceContext.requireSpaceId())).stream()
        .map(UserSpaceRepositoryModel::getUserId)
        .collect(Collectors.toList());
    if (FWList.isEmpty(memberIds)) {
      return FWList.create();
    }

    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setIds(memberIds);
    parameter.setExcludeUserId(loginUserId);
    parameter.setExcludeStatus(UserStatus.CANCELED.getValue());
    if (keyword != null && !keyword.trim().isEmpty()) {
      parameter.setKeyword(keyword.trim());
    }

    List<UserRepositoryModel> userList = userRepository.getUserList(parameter);
    return userList.stream()
        .map(m -> {
          User u = User.from(m);
          // JVM 缓存覆写在线状态
          u.setStatus(userCache.getStatus(m.getUid()));
          return u;
        })
        .collect(java.util.stream.Collectors.toList());
  }

  /**
   * 批量添加好友（双向）
   */
  public void addFriends(List<String> userUids) {
    Long loginUserId = SecurityContext.getUserId();
    String loginUserUid = SecurityContext.getUserUid();
    if (userUids == null || userUids.isEmpty()) {
      return;
    }

    for (String friendUid : userUids) {
      UserRepositoryModel friendUser = userRepository.getUserByUid(friendUid);
      if (friendUser == null) {
        continue;
      }

      // A → B
      userFriendRepository.add(loginUserId, friendUser.getId());

      // B → A（互相好友）
      userFriendRepository.add(friendUser.getId(), loginUserId);

      // Notify both parties
      Map<String, String> payload = Map.of("eventType", UserEventType.FRIEND_ADDED.name());
      wsMessageSender.sendUserEvent(loginUserUid, payload);
      wsMessageSender.sendUserEvent(friendUid, payload);
    }
  }

  /**
   * 删除好友（双向删除）
   */
  public void removeFriend(String friendUid) {
    Long loginUserId = SecurityContext.getUserId();
    String loginUserUid = SecurityContext.getUserUid();

    UserRepositoryModel friendUser = userRepository.getUserByUid(friendUid);
    if (friendUser == null) {
      return;
    }

    // Delete both directions: me → them, them → me
    userFriendRepository.delete(loginUserId, friendUser.getId());
    userFriendRepository.delete(friendUser.getId(), loginUserId);

    // Notify both parties via point-to-point WebSocket
    Map<String, String> payloadToSelf = Map.of("eventType", UserEventType.FRIEND_REMOVED.name(), "friendUid",
        friendUid);
    Map<String, String> payloadToFriend = Map.of("eventType", UserEventType.FRIEND_REMOVED.name(), "friendUid",
        loginUserUid);
    wsMessageSender.sendUserEvent(loginUserUid, payloadToSelf);
    wsMessageSender.sendUserEvent(friendUid, payloadToFriend);
  }

  /**
   * 设置当前用户头像：内置头像走 {@code avatar}，自定义头像先落盘写表、再用拿到的地址。
   *
   * <p>
   * 分支放在 service 判定，controller 只做转发。
   */
  public User updateAvatar(UpdateAvatarRequest request) {
    String avatar = request.getAvatar();
    if (request.getFile() != null && !request.getFile().isEmpty()) {
      avatar = saveAvatar(request.getFile());
    }

    if (avatar == null || avatar.trim().isEmpty()) {
      BizException.throwException("头像地址不能为空");
    }

    Long userId = SecurityContext.getUserId();
    String uid = SecurityContext.getUserUid();
    userRepository.updateAvatarById(userId, avatar);
    userCache.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 自定义头像：校验 → 固定路径落盘，同用户重传直接覆盖。
   *
   * <p>
   * 用户跨空间共用一个头像，路径由 userUid + 扩展名决定，不需要文件表记录，也不带签名（公开资料）。
   */
  private String saveAvatar(MultipartFile file) {
    if (file.getSize() > AVATAR_MAX_SIZE) {
      BizException.throwException("头像文件大小不能超过5MB");
    }
    String originalFilename = file.getOriginalFilename();
    String ext = "";
    if (originalFilename != null && originalFilename.contains(".")) {
      ext = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase(Locale.ROOT);
    }
    if (!AVATAR_EXTENSIONS.contains(ext)) {
      BizException.throwException("仅支持 jpg、jpeg、png、gif、webp 格式的图片");
    }

    String relativePath = fileStorageService.storeAvatar(file, SecurityContext.getUserUid());
    return FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix()) + relativePath.replace("\\", "/");
  }

  /**
   * 更新当前用户个性签名
   */
  public User updatePersonalSignature(String personalSignature, String personalStatus) {
    Long userId = SecurityContext.getUserId();
    String uid = SecurityContext.getUserUid();

    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(userId);
    user.setPersonalSignature(personalSignature);
    user.setPersonalStatus(personalStatus);
    user.setUpdatedUserId(SecurityContext.getUserId());
    userRepository.update(user);
    userCache.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 更新当前用户昵称
   */
  public User updateNickname(String nickname) {
    if (nickname == null || nickname.trim().isEmpty()) {
      BizException.throwException("昵称不能为空");
    }
    String newNickname = nickname.trim();
    if (newNickname.length() > 50) {
      BizException.throwException("昵称最多50个字符");
    }

    Long userId = SecurityContext.getUserId();
    String uid = SecurityContext.getUserUid();

    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(userId);
    user.setNickname(newNickname);
    user.setNicknameInitial(FWPinyinUtil.getNicknameInitial(newNickname));
    user.setNicknameKey(FWPinyinUtil.getNicknameKey(newNickname));
    user.setUpdatedUserId(userId);
    userRepository.update(user);
    userCache.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 更新当前用户账号（登录账号，需唯一）
   */
  public User updateAccount(String account) {
    if (account == null || account.trim().isEmpty()) {
      BizException.throwException("账号不能为空");
    }
    String newAccount = account.trim();
    if (newAccount.length() > 50) {
      BizException.throwException("账号最多50个字符");
    }

    Long userId = SecurityContext.getUserId();
    String uid = SecurityContext.getUserUid();

    UserRepositoryModel current = userRepository.getUserById(userId);
    if (current != null && !newAccount.equals(current.getAccount())
        && userRepository.getUserByAccount(newAccount) != null) {
      BizException.throwException("账号已存在");
    }

    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(userId);
    user.setAccount(newAccount);
    user.setUpdatedUserId(userId);
    userRepository.update(user);
    userCache.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 修改当前用户密码
   */
  public void changePassword(String oldPassword, String newPassword) {
    if (FWString.isNullOrEmpty(oldPassword)) {
      BizException.throwException("请输入原密码");
    }
    if (FWString.isNullOrEmpty(newPassword)) {
      BizException.throwException("请输入新密码");
    }

    Long userId = SecurityContext.getUserId();
    UserRepositoryModel user = userRepository.getUserById(userId);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", userId);
    }
    if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
      BizException.throwException("原密码不正确");
    }
    if (newPassword.equals(oldPassword)) {
      BizException.throwException("新密码不能与原密码相同");
    }

    UserRepositoryModel update = new UserRepositoryModel();
    update.setId(userId);
    update.setPassword(passwordEncoder.encode(newPassword));
    update.setUpdatedUserId(userId);
    userRepository.update(update);
  }

}
