package com.hallo.api.common.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.fw.util.FWDate;

import lombok.Data;

/**
 * 前后端交互的消息传输 DTO（最小结构）
 *
 * <p>发送请求仅携带 uid + from/to + content，其余字段（id/timestamp/status）由服务端
 * 生成或覆盖；回显与历史加载时由服务端补齐。from/to 使用 {@link MessageUserRef}
 * 最小用户结构，避免把冗余用户字段发给前端。
 *
 * @author zhangxiaofeng
 * @date 2025年10月02日 18:53:32
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Message {
  private Long id;

  // 客户端采集的临时ID，用于服务端回显时关联乐观占位消息（不落库）
  private String uid;

  private MessageUserRef from;
  private MessageUserRef to;
  private List<MessageSegment> content;

  /** Search-only canonical plain text returned with search results. */
  private String searchText;

  /** 消息列根消息 id（原 c_quote_id 改名）：null = 根消息（主会话消息）；非 null = 指向该根消息的回复 */
  private Long threadId;

  /** 仅回复发送时有效：是否临时广播到主会话（仅传输，不落库） */
  private Boolean broadcast;

  /** 仅消息列回复（非广播）推送时按接收者标记：该接收者是否关注此消息列。
   *  关注才弹桌面通知；未关注仅用于回复数 +1 / Tab 红点同步 */
  private Boolean follow;

  private Integer status;
  private Integer read;

  /** 消息时间戳（epoch 毫秒） */
  private Long timestamp;

  /** 根消息的回复数（仅主会话消息查询附带，恒非 null） */
  private Integer replyCount;

  /** 根消息的消息列是否有未读回复（仅主会话消息查询附带：关注者视角，非关注者/无未读为 false） */
  private Boolean threadUnread;

  /** 根消息最近回复的参与者（最多 3 个，按最近回复倒序；仅主会话消息查询附带） */
  private List<MessageUserRef> threadParticipants;
  /** 该消息的表情反应（每种表情一条，含当前登录用户是否点过 mine；消息查询附带，无反应时为空列表） */
  private List<MessageReaction> reactions;

  /**
   * 由消息模型构建：from 恒为用户，to 类型取模型 chatType（群聊=GROUP，单聊=USER）
   */
  public static Message of(MessageModel m) {
    Message message = new Message();
    message.setId(m.getId());
    message.setFrom(new MessageUserRef()
        .setId(m.getFromId()).setUid(m.getFromUid()).setNickname(m.getFromNickname())
        .setAvatar(m.getFromAvatar()).setType(UserType.USER));
    message.setTo(new MessageUserRef()
        .setId(m.getToId()).setUid(m.getToUid()).setNickname(m.getToNickname())
        .setAvatar(m.getToAvatar()).setType(m.getChatType()));
    message.setContent(m.getContent());
    message.setThreadId(m.getThreadId());
    message.setStatus(m.getStatus());
    message.setRead(m.getRead());
    message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
    return message;
  }
}
