package com.hallo.api.chat.service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.ChatEventType;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.MessageType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.file.dto.FileContent;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.UserMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.config.FileConfig;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;

/**
 * 聊天业务服务
 *
 * @author shenshijia
 * @date 2026/07/30
 */
@Service
@RequiredArgsConstructor
public class ChatService {

  private final SimpMessagingTemplate messagingTemplate;

  private final UserMessageMapper userMessageMapper;
  private final GroupMessageMapper groupMessageMapper;

  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;

  private final FileRepository fileRepository;
  private final FileConfig fileConfig;

  /**
   * 发送消息
   *
   * @param message
   */
  public void sendMessage(Message message) {
    // 保存消息到数据库
    save(message);

    // 补充文件信息（接收方需要 file.url 来展示图片/文件卡片）
    enrichFileInfo(message);

    // 发送给自己（更新消息ID，更新状态）
    messagingTemplate.convertAndSend(
        "/user/" + message.getFrom().getUid() + "/message",
        message);

    // 群聊：发送给所有群成员
    if (message.getTo().getType() == UserType.GROUP) {
      String groupUid = message.getTo().getUid();
      List<String> userUids = getGroupUserUids(groupUid);
      for (String userUid : userUids) {
        // 不重复发给自己
        if (!userUid.equals(message.getFrom().getUid())) {
          messagingTemplate.convertAndSend(
              "/user/" + userUid + "/message",
              message);
        }
      }
    } else {
      // 单聊：发送给对方
      messagingTemplate.convertAndSend(
          "/user/" + message.getTo().getUid() + "/message",
          message);
    }
  }

  /**
   * 处理消息已读通知
   *
   * @param chatMessage
   */
  public void markAsRead(ChatMessage chatMessage) {
    if (chatMessage.getType() != ChatEventType.READ) {
      return;
    }
    if (UserType.USER.getValue().equals(chatMessage.getTargetType())) {
      // 单聊
      markUserMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
    } else {
      // 群聊
      if (chatMessage.getLastReadMessageId() != null && chatMessage.getLastReadMessageId() > 0) {
        markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId(),
            chatMessage.getLastReadMessageId());
      } else {
        markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
      }
    }
  }

  // ==================== 消息保存 ====================

  /**
   * 保存消息
   *
   * @param message
   */
  public void save(Message message) {
    // 文件/图片消息的 content 由前端传 fileUid，后端统一转为 FileContent JSON 存储
    String content = message.getContent();
    MessageType msgType = message.getMessageType() != null ? message.getMessageType() : MessageType.TEXT;
    if (msgType == MessageType.IMAGE || msgType == MessageType.FILE) {
      content = FileContent.of(content).toJson();
    }

    MessageModel m = new MessageModel()
        .setFromId(message.getFrom().getId())
        .setToId(message.getTo().getId())
        .setMessageType(msgType)
        .setContent(content)
        .setQuoteId(message.getQuoteId())
        .setStatus(message.getStatus() != null ? message.getStatus() : 0)
        .setRead(MessageReadStatus.UNREAD
            .getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.GROUP) {
      groupMessageMapper.add(m);
      // 发送者自己默认已读
      groupMessageMapper.addLastRead(m.getToId(), m.getFromId(), m.getId());
    } else {
      userMessageMapper.add(m);
    }
    // 更新消息ID，并用服务器时间覆盖前端时间戳
    message.setId(m.getId());
    message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
  }

  // ==================== 文件信息补充 ====================

  /**
   * 为单条消息补充文件信息（WebSocket 广播前调用）
   */
  private void enrichFileInfo(Message message) {
    if (message.getFile() != null) {
      return; // 已有文件信息，无需补充
    }
    if (message.getMessageType() != MessageType.IMAGE
        && message.getMessageType() != MessageType.FILE) {
      return;
    }
    FileContent fc = FileContent.fromJson(message.getContent());
    if (fc == null) {
      return;
    }
    String fileUid = fc.getFileUid();
    if (fileUid == null) {
      return;
    }
    FileRepositoryModel fileModel = fileRepository.getByUid(fileUid);
    if (fileModel == null) {
      return;
    }
    String prefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());
    message.setFile(new FileInfo()
        .setFileUid(fileModel.getUid())
        .setUrl(prefix + fileModel.getRelativePath().replace("\\", "/"))
        .setFileName(fileModel.getFileName())
        .setFileSize(fileModel.getFileSize())
        .setMimeType(fileModel.getMimeType()));
  }

  // ==================== 群成员查询 ====================

  /**
   * 获取群成员uid列表
   *
   * @param groupUid
   * @return
   */
  public List<String> getGroupUserUids(String groupUid) {
    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      return BizException.throwException("指定群组不存在:{}", groupUid);
    }

    Integer groupId = groupList.get(0).getId();
    List<Integer> userIds = userGroupRepository.getUserGroupList(groupId).stream()
        .map(UserGroupRepositoryModel::getUserId)
        .collect(Collectors.toList());
    if (FWList.isEmpty(userIds)) {
      return Collections.emptyList();
    }
    return userRepository.getUserListByIds(userIds).stream()
        .map(UserRepositoryModel::getUid)
        .collect(Collectors.toList());
  }

  // ==================== 已读标记 ====================

  /**
   * 标记单聊消息已读
   *
   * @param fromUid
   * @param toUid
   */
  public void markUserMessageAsRead(String fromUid, String toUid) {
    if (fromUid == null || toUid == null) {
      return;
    }

    UserRepositoryModel fromUser = userRepository.getUserByUid(fromUid);
    if (fromUser == null) {
      BizException.throwException("指定用户不存在:{}", fromUid);
    }

    UserRepositoryModel toUser = userRepository.getUserByUid(toUid);
    if (toUser == null) {
      BizException.throwException("指定用户不存在:{}", toUid);
    }

    MessageParameter param = new MessageParameter();
    param.setFrom(fromUser.getId());
    param.setTo(toUser.getId());
    param.setRead(MessageReadStatus.READ.getValue());
    userMessageMapper.update(param);
  }

  /**
   * 标记群聊消息已读（标记到最新消息）
   *
   * @param groupUid
   * @param userUid
   */
  public void markGroupMessageAsRead(String groupUid, String userUid) {
    if (groupUid == null || userUid == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    Long maxMessageId = groupMessageMapper.getMaxMessageId(groupList.get(0).getId());
    if (maxMessageId != null && maxMessageId > 0) {
      markGroupMessageAsRead(groupUid, userUid, maxMessageId);
    }
  }

  /**
   * 更新用户在某群聊中的最后已读消息
   *
   * @param groupUid
   * @param userUid
   * @param lastReadMessageId
   */
  public void markGroupMessageAsRead(String groupUid, String userUid, Long lastReadMessageId) {
    if (groupUid == null || userUid == null || lastReadMessageId == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    UserRepositoryModel user = userRepository.getUserByUid(userUid);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", userUid);
    }

    groupMessageMapper.addLastRead(groupList.get(0).getId(), user.getId(), lastReadMessageId);
  }

  /**
   * 撤回消息（仅发送者本人可撤回）
   *
   * @param request 撤回请求
   * @return 撤回后的消息（status=RECALLED），用于 WebSocket 广播
   */
  public Message recallMessage(ChatMessageRecallRequest request) {
    UserRepositoryModel fromUser = userRepository.getUserByUid(request.getFromUid());
    if (fromUser == null) {
      BizException.throwException("发送者不存在:{}", request.getFromUid());
    }
    Integer currentUserId = fromUser.getId();

    MessageParameter param = new MessageParameter();
    param.setId(request.getMessageId());
    param.setFrom(currentUserId);
    param.setStatus(MessageStatus.RECALLED.getValue());
    int affected;
    if (request.getType() == UserType.GROUP) {
      affected = groupMessageMapper.update(param);
    } else {
      affected = userMessageMapper.update(param);
    }
    if (affected == 0) {
      BizException.throwException("撤回失败：消息不存在或非本人发送");
    }

    // 构造通知消息，用于 WebSocket 推送给双方
    Message recalled = new Message();
    recalled.setId(request.getMessageId());
    recalled.setStatus(MessageStatus.RECALLED.getValue());
    recalled.setFrom(new User()
        .setId(fromUser.getId())
        .setUid(fromUser.getUid())
        .setNickname(fromUser.getNickname())
        .setAvatar(fromUser.getAvatar()));
    // 填充 to.uid 用于 WebSocket 路由
    User to = new User();
    to.setUid(request.getPeerUid());
    to.setType(request.getType());
    recalled.setTo(to);
    return recalled;
  }

}
