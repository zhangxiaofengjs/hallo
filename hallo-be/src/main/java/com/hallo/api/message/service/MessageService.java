package com.hallo.api.message.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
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
   * 取得当前用户与指定用户的消息记录
   *
   * @param request
   * @return
   */
  public List<Message> getLoginUserMessages(MessageRequest request) {
    if (request.getType() == UserType.USER) {
      UserRepositoryModel user = userRepository.getUserByUid(request.getUid());

      if (user == null) {
        return BizException.throwException("指定用户不存在:{}", request.getUid());
      }
      MessageParameter parameter = new MessageParameter();
      parameter.setFrom(SecurityContext.getLoginUserId());
      parameter.setTo(user.getId());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
      List<MessageModel> messageList = userMessageMapper.getMessageList(parameter);
      UserModel dto = new UserModel();
      BeanUtils.copyProperties(user, dto);

      return messageList.stream().map(m -> {
        Message message = new Message();
        message.setId(m.getId());
        if (m.getFromId().equals(dto.getId())) {
          message.setFrom(User.from(dto));
          message.setTo(SecurityContext.getLoginUser());
        } else {
          message.setTo(User.from(dto));
          message.setFrom(SecurityContext.getLoginUser());
        }
        message.setContent(m.getContent());
        message.setTimestamp(m.getTimestamp());
        return message;
      }).collect(Collectors.toList());
    } else if (request.getType() == UserType.GROUP) {
      GroupRepositoryParam groupParameter = new GroupRepositoryParam();
      groupParameter.setUid(request.getUid());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParameter);
      if (groupList.size() == 0) {
        return BizException.throwException("指定群组不存在:{}", request.getUid());
      }

      GroupRepositoryModel groupRepository = groupList.get(0);
      GroupModel group = new GroupModel();
      BeanUtils.copyProperties(groupRepository, group);

      MessageParameter parameter = new MessageParameter();
      parameter.setTo(group.getId());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
      List<MessageModel> messageList = groupMessageMapper.getMessageList(parameter);

      return messageList.stream().map(m -> {
        Message message = new Message();
        message.setId(m.getId());
        UserRepositoryModel user = userRepository.getUserById(m.getFromId());
        if (user != null) {
          UserModel dto = new UserModel();
          BeanUtils.copyProperties(user, dto);
          message.setFrom(User.from(dto));
        }
        message.setTo(User.from(group));
        message.setContent(m.getContent());
        message.setTimestamp(m.getTimestamp());
        return message;
      }).collect(Collectors.toList());
    } else {
      return BizException.throwException("指定类型不存在:{}", request.getType());
    }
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
        .setContent(message.getContent())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.USER) {
      userMessageMapper.add(m);
    } else if (message.getTo().getType() == UserType.GROUP) {
      groupMessageMapper.add(m);
    } else {
      BizException.throwException("未知的用户类型:{}", message.getTo().getType());
    }
    // 更新消息ID
    message.setId(m.getId());
  }
}
