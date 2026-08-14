package com.hallo.api.message.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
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
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;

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
    if (FWList.isEmpty(groupList)) {
      return FWList.create();
    }
    GroupModel group = new GroupModel();
    BeanUtils.copyProperties(groupList.get(0), group);

    MessageParameter parameter = new MessageParameter();
    parameter.setTo(group.getId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
    // 群聊无 c_read 列，已读状态由登录用户的已读游标实时计算
    parameter.setLoginUserId(SecurityContext.getLoginUserId());
    List<MessageModel> messageList = groupMessageMapper.getMessageList(parameter);

    // 批量查询所有发送者，避免 N+1
    List<Integer> senderIds = messageList.stream()
        .map(MessageModel::getFromId)
        .distinct()
        .collect(Collectors.toList());
    final Map<Integer, UserRepositoryModel> senderMap;
    if (!senderIds.isEmpty()) {
      senderMap = userRepository.getUserListByIds(senderIds).stream()
          .collect(Collectors.toMap(UserRepositoryModel::getId, Function.identity()));
    } else {
      senderMap = Collections.emptyMap();
    }

    List<Message> messages = messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setTo(MessageUserRef.of(User.from(group)));
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      UserRepositoryModel sender = senderMap.get(m.getFromId());
      if (sender != null) {
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(sender, dto);
        message.setFrom(MessageUserRef.of(User.from(dto)));
      }
      return message;
    }).collect(Collectors.toList());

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
      message.setContent(m.getContent());
      message.setQuoteId(m.getQuoteId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      if (m.getFromId().equals(other.getId())) {
        message.setFrom(MessageUserRef.of(User.from(other)));
        message.setTo(MessageUserRef.of(SecurityContext.getLoginUser()));
      } else {
        message.setTo(MessageUserRef.of(User.from(other)));
        message.setFrom(MessageUserRef.of(SecurityContext.getLoginUser()));
      }
      return message;
    }).collect(Collectors.toList());

    return messages;
  }

}
