package com.hallo.api.common.dto;


import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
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
public class User {
  private Integer id;
  private String uid;
  private String account;
  private String nickname;
  private String mail;
  private String avatar;
  private UserStatus status;
  private UserType type;
  private UserRoleType role;
  private String personalSignature;
  private String personalStatus;
  private String nicknameInitial;
  private String nicknameKey;
  private Integer unread;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private LocalDateTime lastMessageTime;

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
        .setNicknameInitial(FWPinyinUtil.getNicknameInitial(name))
        .setNicknameKey(FWPinyinUtil.getNicknameKey(name));
  }
}