package com.hallo.api.user.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.time.ZoneId;

import org.springframework.beans.BeanUtils;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.enums.EventType;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.enums.UserGroupType;
import com.hallo.api.user.dto.GroupMessageInfo;
import com.hallo.api.user.dto.UserMessageInfo;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.api.user.mapper.UserMessageInfoMapper;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.UserFriendMapper;
import com.hallo.api.user.mapper.UserGroupMapper;
import com.hallo.api.user.mapper.UserMapper;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.user.mapper.parameter.UserFriendParameter;
import com.hallo.api.user.mapper.parameter.UserGroupParameter;
import com.hallo.api.user.mapper.parameter.UserParameter;
import com.hallo.api.user.models.UserGroup;
import com.hallo.fw.config.HalloConfig;
import com.hallo.fw.context.LoginUserContext;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {
  private final UserRepository userRepository;

  private final LoginUserContext loginUserContext;

  private final UserGroupMapper userGroupMapper;

  private final GroupRepository groupRepository;

  private final UserFriendMapper userFriendMapper;

  private final UserMapper userMapper;

  private final UserMessageInfoMapper userMessageInfoMapper;
  private final GroupMessageInfoMapper groupMessageInfoMapper;
  private final HalloConfig halloConfig;
  private final SimpMessagingTemplate messagingTemplate;

  private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");


  /**
   * 取得当前用户的群组和联系人
   *
   * @param userId
   * @return
   */
  public List<UserGroup> getLoginUserGroups() {
    Integer userId = SecurityContext.getLoginUserId();

    List<UserGroup> result = new ArrayList<>();

    // 取得收藏的联系人或者群组
    UserGroup favUserGroup = new UserGroup();
    favUserGroup.setType(UserGroupType.FAVORITE);
    favUserGroup.setUsers(FWList.create());
    result.add(favUserGroup);

    // 取得群组
    UserGroupParameter gp = new UserGroupParameter();
    gp.setUserId(userId);
    List<GroupModel> groups = userGroupMapper.getGroupList(gp);

    UserGroup userGroup = new UserGroup();
    userGroup.setType(UserGroupType.GROUP);
    userGroup.setUsers(FWList.create());
    result.add(userGroup);

    groups.stream().map(g -> User.from(g)).forEach(userGroup.getUsers()::add);

    // 批量查询群组的未读数和最后消息时间
    List<Integer> groupIds = groups.stream().map(GroupModel::getId).collect(Collectors.toList());
    Map<Integer, GroupMessageInfo> groupInfoMap = new HashMap<>();
    if (!groupIds.isEmpty()) {
      List<GroupMessageInfo> groupInfoList = groupMessageInfoMapper.getGroupMessageInfoList(userId, groupIds);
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
      u.setLastMessageTime(info != null && info.getLastMessageTime() != null ? info.getLastMessageTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
    }
    userGroup.getUsers().sort(Comparator.comparing(User::getLastMessageTime, Comparator.nullsLast(Comparator.reverseOrder())));

    // 取得联系人
    UserFriendParameter parameter = new UserFriendParameter();
    parameter.setUserId(userId);
    List<UserModel> users = userFriendMapper.getFriendList(parameter);

    // 批量查询联系人的未读数和最后消息时间
    List<Integer> contactIds = users.stream().map(UserModel::getId).collect(Collectors.toList());
    Map<Integer, UserMessageInfo> infoMap = new HashMap<>();
    if (!contactIds.isEmpty()) {
      List<UserMessageInfo> infoList = userMessageInfoMapper.getUserMessageInfoList(userId, contactIds);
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
      UserMessageInfo info = infoMap.get(c.getId());
      u.setUnread(info != null ? info.getUnread() : 0);
      u.setLastMessageTime(info != null && info.getLastMessageTime() != null ? info.getLastMessageTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
      return u;
    }).sorted(Comparator.comparing(User::getLastMessageTime, Comparator.nullsLast(Comparator.reverseOrder())))
        .forEach(friendUserGroup.getUsers()::add);

    return result;
  }

  /**
   * 取得当前登录用户信息
   *
   * @param userId
   * @return
   */
  public User getLoginUser() {
    UserRepositoryModel user = userRepository.getUserById(SecurityContext.getLoginUserId());
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", SecurityContext.getLoginUserId());
    }
    UserModel dto = new UserModel();
    BeanUtils.copyProperties(user, dto);

    return User.from(dto);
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
      UserModel dto = new UserModel();
      BeanUtils.copyProperties(user, dto);
      return User.from(dto);
    } else if (request.getType() == UserType.GROUP) {
      GroupRepositoryParam groupParameter = new GroupRepositoryParam();
      groupParameter.setUid(request.getUid());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParameter);
      if (groupList.size() == 0) {
        BizException.throwException("指定群组不存在:{}", request.getUid());
      }
      GroupModel group = new GroupModel();
      BeanUtils.copyProperties(groupList.get(0), group);
      return User.from(group);
    } else {
      return BizException.throwException("指定类型不存在:{}", request.getType());
    }
  }

  /**
   * 取得所有用户（排除自身和已注销用户），支持关键词搜索
   */
  public List<User> getAllUsers(String keyword) {
    Integer loginUserId = SecurityContext.getLoginUserId();

    UserParameter parameter = new UserParameter();
    parameter.setExcludeUserId(loginUserId);
    parameter.setExcludeStatus(UserStatus.CANCELED.getValue());
    if (keyword != null && !keyword.trim().isEmpty()) {
      parameter.setKeyword(keyword.trim());
    }

    List<UserModel> userList = userMapper.getUserList(parameter);
    return userList.stream()
        .map(User::from)
        .collect(java.util.stream.Collectors.toList());
  }

  /**
   * 批量添加好友（双向）
   */
  public void addFriends(List<String> userUids) {
    Integer loginUserId = SecurityContext.getLoginUserId();
    String loginUserUid = SecurityContext.getLoginUserUid();
    if (userUids == null || userUids.isEmpty()) {
      return;
    }

    for (String friendUid : userUids) {
      UserRepositoryModel friendUser = userRepository.getUserByUid(friendUid);
      if (friendUser == null) {
        continue;
      }

      UserFriendParameter parameter = new UserFriendParameter();
      // A → B
      parameter.setUserId(loginUserId);
      parameter.setFriendId(friendUser.getId());
      userFriendMapper.insertFriend(parameter);

      // B → A（互相好友）
      parameter.setUserId(friendUser.getId());
      parameter.setFriendId(loginUserId);
      userFriendMapper.insertFriend(parameter);

      // Notify both parties
      Map<String, String> payload = Map.of("eventType", EventType.FRIEND_ADDED.name());
      messagingTemplate.convertAndSendToUser(loginUserUid, "/events", payload);
      messagingTemplate.convertAndSendToUser(friendUid, "/events", payload);
    }
  }

  /**
   * 删除好友（双向删除）
   */
  public void removeFriend(String friendUid) {
    Integer loginUserId = SecurityContext.getLoginUserId();
    String loginUserUid = SecurityContext.getLoginUserUid();

    UserRepositoryModel friendUser = userRepository.getUserByUid(friendUid);
    if (friendUser == null) {
      return;
    }

    // Delete both directions: me → them, them → me
    UserFriendParameter parameter = new UserFriendParameter();
    parameter.setUserId(loginUserId);
    parameter.setFriendId(friendUser.getId());
    userFriendMapper.deleteFriend(parameter);

    parameter.setUserId(friendUser.getId());
    parameter.setFriendId(loginUserId);
    userFriendMapper.deleteFriend(parameter);

    // Notify both parties via point-to-point WebSocket
    Map<String, String> payloadToSelf = Map.of("eventType", EventType.FRIEND_REMOVED.name(), "friendUid", friendUid);
    Map<String, String> payloadToFriend = Map.of("eventType", EventType.FRIEND_REMOVED.name(), "friendUid", loginUserUid);
    messagingTemplate.convertAndSendToUser(loginUserUid, "/events", payloadToSelf);
    messagingTemplate.convertAndSendToUser(friendUid, "/events", payloadToFriend);
  }

  /**
   * 获取系统默认头像列表
   */
  public List<String> getDefaultAvatars() {
    return halloConfig.getDefaultAvatars();
  }

  /**
   * 更新当前用户头像（选择系统默认头像）
   */
  public User updateAvatar(String avatar) {
    if (avatar == null || avatar.trim().isEmpty()) {
      BizException.throwException("头像地址不能为空");
    }
    if (!getDefaultAvatars().contains(avatar)) {
      BizException.throwException("不支持的头像地址");
    }

    Integer userId = SecurityContext.getLoginUserId();
    String uid = SecurityContext.getLoginUserUid();
    userRepository.updateAvatarById(userId, avatar);
    loginUserContext.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 上传并更新当前用户头像
   */
  public User uploadAvatar(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      BizException.throwException("请选择要上传的头像文件");
    }
    if (file.getSize() > halloConfig.getMaxSize()) {
      BizException.throwException("头像文件大小不能超过2MB");
    }

    String extension = getAllowedExtension(file.getOriginalFilename());
    if (extension == null) {
      BizException.throwException("仅支持 jpg、jpeg、png、gif、webp 格式的图片");
    }

    Integer userId = SecurityContext.getLoginUserId();
    String uid = SecurityContext.getLoginUserUid();
    String filename = uid + extension;
    String avatarUploadDir = halloConfig.getUploadAvatarsDir();
    Path uploadDir = Paths.get(avatarUploadDir);

    try {
      Files.createDirectories(uploadDir);
      Path target = uploadDir.resolve(filename);
      file.transferTo(target.toFile());
    } catch (IOException e) {
      return BizException.throwException("头像上传失败");
    }

    String avatarUrl = halloConfig.getUploadAvatarsUrlPrefix() + filename;
    userRepository.updateAvatarById(userId, avatarUrl);
    loginUserContext.clearUserCache(uid);
    return getLoginUser();
  }

  /**
   * 更新当前用户个性签名
   */
  public User updatePersonalSignature(String personalSignature, String personalStatus) {
    Integer userId = SecurityContext.getLoginUserId();
    String uid = SecurityContext.getLoginUserUid();

    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(userId);
    user.setPersonalSignature(personalSignature);
    user.setPersonalStatus(personalStatus);
    user.setUpdatedUserId(SecurityContext.getLoginUserId());
    userRepository.update(user);
    loginUserContext.clearUserCache(uid);
    return getLoginUser();
  }

  private String getAllowedExtension(String filename) {
    if (filename == null || filename.trim().isEmpty()) {
      return null;
    }
    String lowerName = filename.toLowerCase(Locale.ROOT);
    for (String extension : ALLOWED_EXTENSIONS) {
      if (lowerName.endsWith(extension)) {
        return extension;
      }
    }
    return null;
  }

}
