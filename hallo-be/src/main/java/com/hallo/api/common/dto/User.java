package com.hallo.api.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hallo.api.common.HalloConstants;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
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

  private Long lastMessageTime;

  public static User from(UserModel user) {
    String nickname = user.getNickname();
    String initial = user.getNicknameInitial();
    String key = user.getNicknameKey();
    if (initial == null || initial.isBlank()) {
      initial = FWPinyinUtil.getNicknameInitial(nickname);
    }
    if (key == null || key.isBlank()) {
      key = FWPinyinUtil.getNicknameKey(nickname);
    }
    return new User()
        .setId(user.getId())
        .setUid(user.getUid())
        .setAccount(user.getAccount())
        .setNickname(nickname)
        .setAvatar(user.getAvatar())
        .setType(UserType.USER)
        .setMail(user.getMail())
        .setStatus(user.getStatus())
        .setRole(user.getRole())
        .setIsBot(HalloConstants.SYSTEM_BOT_ACCOUNT.equals(user.getAccount()))
        .setPersonalSignature(user.getPersonalSignature())
        .setPersonalStatus(user.getPersonalStatus())
        .setNicknameInitial(initial)
        .setNicknameKey(key);
  }

  public static User from(UserRepositoryModel user) {
    String nickname = user.getNickname();
    String initial = user.getNicknameInitial();
    String key = user.getNicknameKey();
    if (initial == null || initial.isBlank()) {
      initial = FWPinyinUtil.getNicknameInitial(nickname);
    }
    if (key == null || key.isBlank()) {
      key = FWPinyinUtil.getNicknameKey(nickname);
    }
    return new User()
        .setId(user.getId())
        .setUid(user.getUid())
        .setAccount(user.getAccount())
        .setNickname(nickname)
        .setAvatar(user.getAvatar())
        .setType(UserType.USER)
        .setMail(user.getMail())
        .setStatus(user.getStatus())
        .setRole(user.getRole())
        .setIsBot(HalloConstants.SYSTEM_BOT_ACCOUNT.equals(user.getAccount()))
        .setPersonalSignature(user.getPersonalSignature())
        .setPersonalStatus(user.getPersonalStatus())
        .setNicknameInitial(initial)
        .setNicknameKey(key);
  }

  public static User from(GroupModel g) {
    String name = g.getName();
    return new User()
        .setId(g.getId())
        .setUid(g.getUid())
        .setAccount(g.getUid())
        .setNickname(name)
        .setAvatar(g.getAvatar())
        .setType(UserType.GROUP)
        .setMail("")
        .setStatus(UserStatus.ONLINE)
        .setRole(UserRoleType.USER)
        .setIsBot(false)
        .setNicknameInitial(FWPinyinUtil.getNicknameInitial(name))
        .setNicknameKey(FWPinyinUtil.getNicknameKey(name));
  }
}