package com.hallo.api.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.util.FWPinyinUtil;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 联系人抽象
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:48:00
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class User {
  private Long id;
  private String uid;
  private String account;
  private String nickname;
  private String mail;
  private String avatar;
  private UserStatus status;
  private UserType type;
  private UserRoleType role;
  private Boolean isBot;
  private String personalSignature;
  private String personalStatus;
  private String nicknameInitial;
  private String nicknameKey;
  private Integer unread;

  /** 未读消息中 @了本人（含 @所有人）的条数 */
  private Integer mentionUnread;

  /** 未读消息中 群公告 的条数 */
  private Integer announcementUnread;

  /** 未读消息中 群签到 的条数 */
  private Integer checkinUnread;

  private Long lastMessageTime;

  public static User from(UserModel user) {
    return fromUser(user.getId(), user.getUid(), user.getAccount(), user.getNickname(), user.getAvatar(),
        user.getMail(), user.getStatus(), user.getRole(), user.getPersonalSignature(),
        user.getPersonalStatus(), user.getNicknameInitial(), user.getNicknameKey());
  }

  public static User from(UserRepositoryModel user) {
    return fromUser(user.getId(), user.getUid(), user.getAccount(), user.getNickname(), user.getAvatar(),
        user.getMail(), user.getStatus(), user.getRole(), user.getPersonalSignature(),
        user.getPersonalStatus(), user.getNicknameInitial(), user.getNicknameKey());
  }

  private static User fromUser(Long id, String uid, String account, String nickname, String avatar,
      String mail, UserStatus status, UserRoleType role, String personalSignature, String personalStatus,
      String nicknameInitial, String nicknameKey) {
    String initial = nicknameInitial;
    String key = nicknameKey;
    if (initial == null || initial.isBlank()) {
      initial = FWPinyinUtil.getNicknameInitial(nickname);
    }
    if (key == null || key.isBlank()) {
      key = FWPinyinUtil.getNicknameKey(nickname);
    }
    return new User()
        .setId(id)
        .setUid(uid)
        .setAccount(account)
        .setNickname(nickname)
        .setAvatar(avatar)
        .setType(UserType.USER)
        .setMail(mail)
        .setStatus(status)
        .setRole(role)
        .setIsBot(HalloConstants.SYSTEM_BOT_ACCOUNT.equals(account))
        .setPersonalSignature(personalSignature)
        .setPersonalStatus(personalStatus)
        .setNicknameInitial(initial)
        .setNicknameKey(key);
  }

  public static User from(GroupModel g) {
    return fromGroup(g.getId(), g.getUid(), g.getName(), g.getAvatar());
  }

  public static User from(GroupRepositoryModel g) {
    return fromGroup(g.getId(), g.getUid(), g.getName(), g.getAvatar());
  }

  public static User fromGroup(Long id, String uid, String name, String avatar) {
    return new User()
        .setId(id)
        .setUid(uid)
        .setAccount(uid)
        .setNickname(name)
        .setAvatar(avatar)
        .setType(UserType.GROUP)
        .setMail("")
        .setStatus(UserStatus.ONLINE)
        .setRole(UserRoleType.USER)
        .setIsBot(false)
        .setNicknameInitial(FWPinyinUtil.getNicknameInitial(name))
        .setNicknameKey(FWPinyinUtil.getNicknameKey(name));
  }
}