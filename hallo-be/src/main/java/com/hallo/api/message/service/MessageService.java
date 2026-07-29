package com.hallo.api.message.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.file.dto.FileContent;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.config.FileConfig;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWPath;

import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.shared.repository.UserGroupRepository;

import com.hallo.api.message.mapper.UserMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MessageService {
  private final UserMessageMapper userMessageMapper;

  private final GroupMessageMapper groupMessageMapper;

  private final UserGroupRepository userGroupRepository;

  private final GroupRepository groupRepository;

  private final UserRepository userRepository;

  private final FileRepository fileRepository;

  private final FileConfig fileConfig;


  /** 默认每次加载消息条数 */
  private static final int DEFAULT_LIMIT = 10;

  /**
   * 取得当前用户与指定目标的消息记录
   *
   * @param request 指定目标
   * @return
   */
  public List<Message> getLoginUserMessages(MessageRequest request) {
    if (request.getType() == UserType.GROUP) {
      return loadGroupMessages(request);
    }
    if (request.getType() == UserType.USER) {
      return loadUserMessages(request);
    }
    return BizException.throwException("未知的消息类型:{}", request.getType());
  }

  /**
   * 加载群聊消息
   */
  private List<Message> loadGroupMessages(MessageRequest request) {
    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(request.getUid());
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      return BizException.throwException("指定群组不存在:{}", request.getUid());
    }
    GroupModel group = new GroupModel();
    BeanUtils.copyProperties(groupList.get(0), group);

    MessageParameter parameter = new MessageParameter();
    parameter.setTo(group.getId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
    List<MessageModel> messageList = groupMessageMapper.getMessageList(parameter);

    List<Message> messages = messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setTo(User.from(group));
      message.setMessageType(m.getMessageType());
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setTimestamp(toEpochMs(m.getTimestamp()));
      UserRepositoryModel sender = userRepository.getUserById(m.getFromId());
      if (sender != null) {
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(sender, dto);
        message.setFrom(User.from(dto));
      }
      return message;
    }).collect(Collectors.toList());

    enrichFileInfo(messages);
    return messages;
  }

  /**
   * 加载单聊消息
   */
  private List<Message> loadUserMessages(MessageRequest request) {
    UserRepositoryModel user = userRepository.getUserByUid(request.getUid());
    if (user == null) {
      return BizException.throwException("指定用户不存在:{}", request.getUid());
    }
    UserModel other = new UserModel();
    BeanUtils.copyProperties(user, other);

    MessageParameter parameter = new MessageParameter();
    parameter.setFrom(SecurityContext.getLoginUserId());
    parameter.setTo(other.getId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
    List<MessageModel> messageList = userMessageMapper.getMessageList(parameter);

    List<Message> messages = messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setMessageType(m.getMessageType());
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(toEpochMs(m.getTimestamp()));
      if (m.getFromId().equals(other.getId())) {
        message.setFrom(User.from(other));
        message.setTo(SecurityContext.getLoginUser());
      } else {
        message.setTo(User.from(other));
        message.setFrom(SecurityContext.getLoginUser());
      }
      return message;
    }).collect(Collectors.toList());

    enrichFileInfo(messages);
    return messages;
  }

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

    userMessageMapper.markAsRead(fromUser.getId(), toUser.getId());
  }

  /**
   * 标记群聊消息已读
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

    groupMessageMapper.upsertLastRead(groupList.get(0).getId(), user.getId(), lastReadMessageId);
  }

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
      return java.util.Collections.emptyList();
    }
    return userRepository.getUserListByIds(userIds).stream()
        .map(UserRepositoryModel::getUid)
        .collect(Collectors.toList());
  }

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
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.GROUP) {
      groupMessageMapper.add(m);
      // 发送者自己默认已读
      groupMessageMapper.upsertLastRead(m.getToId(), m.getFromId(), m.getId());
    } else {
      userMessageMapper.add(m);
    }
    // 更新消息ID，并用服务器时间覆盖前端时间戳
    message.setId(m.getId());
    message.setTimestamp(toEpochMs(m.getTimestamp()));
  }

  /** LocalDateTime → epoch 毫秒（使用 JVM 系统默认时区） */
  private static Long toEpochMs(LocalDateTime dt) {
    if (dt == null) return null;
    return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  }

  /**
   * 为单条消息补充文件信息（WebSocket 广播前调用）
   */
  public void enrichFileInfo(Message message) {
    if (message.getFile() != null) {
      return; // 已有文件信息，无需补充
    }
    if (message.getMessageType() != MessageType.IMAGE
        && message.getMessageType() != MessageType.FILE) {
      return;
    }
    FileRepositoryModel fileModel = resolveFileRepositoryModel(message.getContent());
    if (fileModel == null) {
      return; // 旧格式，content 中直接有 url 等字段
    }
    message.setFile(toFileInfo(fileModel));
  }

  /**
   * 批量补充文件信息（查询时调用）
   */
  private void enrichFileInfo(List<Message> messages) {
    List<String> fileUids = new ArrayList<>();
    Map<Message, String> messageFileUidMap = new HashMap<>();

    for (Message msg : messages) {
      if (msg.getMessageType() != MessageType.IMAGE
          && msg.getMessageType() != MessageType.FILE) {
        continue;
      }
      String fileUid = parseFileUid(msg.getContent());
      if (fileUid != null) {
        fileUids.add(fileUid);
        messageFileUidMap.put(msg, fileUid);
      }
    }

    if (FWList.isEmpty(fileUids)) {
      return;
    }

    List<FileRepositoryModel> fileModels = fileRepository.getByUids(fileUids);
    Map<String, FileRepositoryModel> fileMap = new HashMap<>();
    for (FileRepositoryModel fm : fileModels) {
      fileMap.put(fm.getUid(), fm);
    }

    for (Map.Entry<Message, String> entry : messageFileUidMap.entrySet()) {
      FileRepositoryModel fm = fileMap.get(entry.getValue());
      if (fm != null) {
        entry.getKey().setFile(toFileInfo(fm));
      }
    }
  }

  /**
   * 根据 content 解析 fileUid 并查询 FileRepositoryModel
   */
  private FileRepositoryModel resolveFileRepositoryModel(String content) {
    String fileUid = parseFileUid(content);
    if (fileUid != null) {
      return fileRepository.getByUid(fileUid);
    }
    return null;
  }

  /**
   * 从 c_content 解析 fileUid（通过类型安全的 FileContent 反序列化）
   */
  private String parseFileUid(String content) {
    FileContent fc = FileContent.fromJson(content);
    return fc != null ? fc.getFileUid() : null;
  }

  /**
   * FileRepositoryModel → FileInfo 转换
   */
  private FileInfo toFileInfo(FileRepositoryModel fm) {
    String prefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());
    return new FileInfo()
        .setFileUid(fm.getUid())
        .setUrl(prefix + fm.getRelativePath().replace("\\", "/"))
        .setFileName(fm.getFileName())
        .setFileSize(fm.getFileSize())
        .setMimeType(fm.getMimeType());
  }
}
