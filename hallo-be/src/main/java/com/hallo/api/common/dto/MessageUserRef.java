package com.hallo.api.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 消息 from/to 的最小用户结构：仅携带接收方渲染与后端路由所需的字段
 * （id/uid/nickname/avatar/type），避免把 account、mail、个性签名等
 * 冗余字段随消息发给前端。
 *
 * @author zhangxiaofeng
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MessageUserRef {
  /** 后端落库所需（fromId / toId） */
  private Long id;
  private String uid;
  private String nickname;
  private String avatar;
  private UserType type;

  /** 从完整 User 裁剪为消息最小视图 */
  public static MessageUserRef of(User user) {
    if (user == null) {
      return null;
    }
    return new MessageUserRef()
        .setId(user.getId())
        .setUid(user.getUid())
        .setNickname(user.getNickname())
        .setAvatar(user.getAvatar())
        .setType(user.getType());
  }

  /** 从用户仓库模型直接裁剪，避免 User/Model 中间层复制 */
  public static MessageUserRef of(UserRepositoryModel user) {
    if (user == null) {
      return null;
    }
    return new MessageUserRef()
        .setId(user.getId())
        .setUid(user.getUid())
        .setNickname(user.getNickname())
        .setAvatar(user.getAvatar())
        .setType(UserType.USER);
  }

  /** 从群组仓库模型直接裁剪，避免 User/Model 中间层复制 */
  public static MessageUserRef of(GroupRepositoryModel group) {
    if (group == null) {
      return null;
    }
    return new MessageUserRef()
        .setId(group.getId())
        .setUid(group.getUid())
        .setNickname(group.getName())
        .setAvatar(group.getAvatar())
        .setType(UserType.GROUP);
  }
}
