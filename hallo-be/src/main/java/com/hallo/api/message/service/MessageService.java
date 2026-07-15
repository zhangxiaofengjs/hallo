package com.hallo.api.message.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageType;
import com.hallo.api.common.enums.UserType;

import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.UserMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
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

  private final GroupRepository groupRepository;

  private final UserRepository userRepository;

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
    if (groupList.isEmpty()) {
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

    return messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setTo(User.from(group));
      message.setMessageType(m.getMessageType());
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setTimestamp(m.getTimestamp());
      UserRepositoryModel sender = userRepository.getUserById(m.getFromId());
      if (sender != null) {
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(sender, dto);
        message.setFrom(User.from(dto));
      }
      return message;
    }).collect(Collectors.toList());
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

    return messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setMessageType(m.getMessageType());
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setTimestamp(m.getTimestamp());
      if (m.getFromId().equals(other.getId())) {
        message.setFrom(User.from(other));
        message.setTo(SecurityContext.getLoginUser());
      } else {
        message.setTo(User.from(other));
        message.setFrom(SecurityContext.getLoginUser());
      }
      return message;
    }).collect(Collectors.toList());
  }

  /**
   * 保存消息
   *
   * @param message
   */
  public void save(Message message) {
    MessageModel m = new MessageModel()
        .setFromId(message.getFrom().getId())
        .setToId(message.getTo().getId())
        .setMessageType(message.getMessageType() != null ? message.getMessageType() : MessageType.TEXT)
        .setContent(message.getContent())
        .setQuoteId(message.getQuoteId())
        .setStatus(message.getStatus() != null ? message.getStatus() : 0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.GROUP) {
      groupMessageMapper.add(m);
    } else {
      userMessageMapper.add(m);
    }
    // 更新消息ID
    message.setId(m.getId());
  }
}
