package com.hallo.api.system.config.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.HalloConstants;
import com.hallo.api.common.enums.SystemConfigCategory;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.components.ai.AiChatClientFactory;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserFriendRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.system.config.dto.request.SystemConfigRequest;
import com.hallo.api.system.config.dto.response.IceServerConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SystemConfigService {
  private record TabInfo(String tabKey, String tabTitle, List<ItemInfo> items) {
  }

  private record ItemInfo(String key, String value, String comment, String editType, boolean required) {
  }

  private final SystemConfigRepository systemConfigRepository;
  private final AiChatClientFactory aiChatClientFactory;
  private final UserCache userCache;
  private final UserRepository userRepository;
  private final UserFriendRepository userFriendRepository;
  private final WsMessageSender wsMessageSender;

  /**
   * 获取按分类分组的配置项列表
   *
   * @return
   */
  public List<TabInfo> getGroupedAll() {
    List<SystemConfigRepositoryModel> all = systemConfigRepository.getAll();
    Map<String, SystemConfigRepositoryModel> configByKey = all.stream()
        .collect(Collectors.toMap(SystemConfigRepositoryModel::getKey, Function.identity()));

    return Arrays.stream(SystemConfigCategory.values())
        .map(cat -> new TabInfo(cat.getCode(), cat.getValue(), buildItems(cat, configByKey)))
        .toList();
  }

  /**
   * 组装某一分类下的配置项。机器人头像取自机器人用户记录而不是 system_config，
   * 这里作为一个普通项一并下发，前端无需再单独拉取。
   */
  private List<ItemInfo> buildItems(SystemConfigCategory category,
      Map<String, SystemConfigRepositoryModel> configByKey) {
    List<ItemInfo> items = category.getKeys().stream()
        .map(configKey -> toItem(configKey, configByKey.get(configKey.getKey())))
        .filter(Objects::nonNull)
        .collect(Collectors.toCollection(ArrayList::new));
    if (category == SystemConfigCategory.AI) {
      SystemConfigKey avatarKey = SystemConfigKey.AI_BOT_AVATAR;
      items.add(0, new ItemInfo(avatarKey.getKey(), getBotAvatar(), avatarKey.getComment(),
          avatarKey.getEditType(), avatarKey.isRequired()));
    }
    return items;
  }

  private ItemInfo toItem(SystemConfigKey configKey, SystemConfigRepositoryModel cfg) {
    if (cfg == null) {
      return null;
    }
    return new ItemInfo(cfg.getKey(), cfg.getValue(),
        configKey.getComment(), configKey.getEditType(), configKey.isRequired());
  }

  /**
   * 更新单个配置项
   *
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void update(SystemConfigRequest request) {
    SecurityContext.requireAdmin();

    // 机器人头像不是 system_config 行，单独走机器人用户头像更新（含缓存清理与好友广播）
    if (SystemConfigKey.AI_BOT_AVATAR.getKey().equals(request.getKey())) {
      updateBotAvatar(request.getValue());
      return;
    }

    // 校验配置项是否存在
    SystemConfigRepositoryModel existing = systemConfigRepository.getByKey(request.getKey());
    if (existing == null) {
      BizException.throwException("配置项不存在");
    }

    SystemConfigKey configKey = SystemConfigKey.of(existing.getKey());
    String value = request.getValue() == null ? "" : request.getValue().trim();

    if (value.isEmpty()) {
      // 仅必填项不允许留空，其余项允许清空
      if (configKey != null && configKey.isRequired()) {
        BizException.throwException("配置值不能为空");
      }
    } else if (configKey != null) {
      // 非空值才做格式校验
      validateValue(configKey.getEditType(), value);
    }

    SystemConfigRepositoryModel model = new SystemConfigRepositoryModel();
    model.setId(existing.getId());
    model.setValue(value);
    model.setUpdatedUserId(SecurityContext.getUserId());
    systemConfigRepository.update(model);

    // AI 配置热更新：清除 ChatClient 缓存与机器人缓存使新配置即时生效
    if (configKey != null && SystemConfigCategory.AI.getKeys().contains(configKey)) {
      aiChatClientFactory.invalidate();
      userCache.clearHalloBot();
    }
  }

  /**
   * 获取 WebRTC ICE 服务器列表（供前端构建 RTCPeerConnection iceServers）
   *
   * <p>
   * 由系统配置 webrtc.* 组装：webrtc.turn-url 存在时先生成本地 STUN 直连 + TURN
   * 中继（udp/tcp），webrtc.stun-urls 透传公网备选 STUN。管理后台改配置即时生效，
   * 无需重建前端。所有键均未配置时返回空列表，前端会回退到自己的默认值。
   *
   * @return
   */
  public List<IceServerConfig> getIceServers() {
    List<IceServerConfig> servers = new ArrayList<>();

    String turnUrl = getValue(SystemConfigKey.WEBRTC_TURN_URL);
    if (turnUrl != null && !turnUrl.isBlank()) {
      servers.add(IceServerConfig.stun("stun:" + turnUrl));

      String username = getValue(SystemConfigKey.WEBRTC_TURN_USERNAME);
      if (username != null && !username.isBlank()) {
        String credential = getValue(SystemConfigKey.WEBRTC_TURN_CREDENTIAL);
        servers.add(IceServerConfig.turn("turn:" + turnUrl + "?transport=udp", username, credential));
        servers.add(IceServerConfig.turn("turn:" + turnUrl + "?transport=tcp", username, credential));
      }
    }

    String stunUrls = getValue(SystemConfigKey.WEBRTC_STUN_URLS);
    if (stunUrls != null && !stunUrls.isBlank()) {
      for (String url : stunUrls.split(",")) {
        String u = url.trim();
        if (!u.isEmpty()) {
          servers.add(IceServerConfig.stun(u));
        }
      }
    }

    return servers;
  }

  /**
   * 获取可配置的消息表情反应集合（逗号分隔，管理后台可改）
   *
   * @return 表情列表（如 ["👍","❤️"]），未配置或空白时返回空列表
   */
  public List<String> getReactions() {
    return systemConfigRepository.getValue(SystemConfigKey.MESSAGE_REACTIONS.getKey(), List.of());
  }

  /**
   * 获取系统机器人当前头像（未初始化返回空串）
   */
  public String getBotAvatar() {
    UserRepositoryModel bot = userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    return bot == null ? "" : bot.getAvatar();
  }

  /**
   * 更新系统机器人头像（默认头像文件名或自定义上传的 URL），改完清缓存并广播好友即时生效
   */
  public void updateBotAvatar(String avatar) {
    SecurityContext.requireAdmin();
    if (avatar == null || avatar.trim().isEmpty()) {
      BizException.throwException("头像不能为空");
    }

    UserRepositoryModel bot = userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
    if (bot == null) {
      BizException.throwException("聊天机器人未初始化");
    }

    String newAvatar = avatar.trim();
    userRepository.updateAvatarById(bot.getId(), newAvatar);
    userCache.clearHalloBot();

    // 广播头像变更事件给所有好友，联系人列表实时刷新（无需重新拉取）
    List<String> friendUids = userFriendRepository.getFriendUids(bot.getId());
    if (friendUids != null && !friendUids.isEmpty()) {
      Map<String, String> payload = Map.of(
          "eventType", UserEventType.USER_AVATAR_UPDATED.name(),
          "userUid", bot.getUid(),
          "avatar", newAvatar);
      for (String uid : friendUids) {
        wsMessageSender.sendUserEvent(uid, payload);
      }
    }
  }

  /**
   * 按键读取系统配置值（未配置或空白时返回 null，保证 IceServerConfig 空字段序列化省略）
   *
   * @param key
   * @return
   */
  private String getValue(SystemConfigKey key) {
    String value = systemConfigRepository.getValue(key.getKey(), "");
    return value.isEmpty() ? null : value;
  }

  private void validateValue(String editType, String value) {
    if (SystemConfigKey.EDIT_TYPE_BOOLEAN.equals(editType)) {
      if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
        BizException.throwException("配置值必须为 true 或 false");
      }
    } else if (SystemConfigKey.EDIT_TYPE_INTEGER.equals(editType)) {
      if (!value.matches("\\d+")) {
        BizException.throwException("配置值必须为整数");
      }
    } else if (SystemConfigKey.EDIT_TYPE_NUMBER.equals(editType)) {
      if (!value.matches("\\d+(\\.\\d+)?")) {
        BizException.throwException("配置值必须为数字");
      }
    } else if (SystemConfigKey.EDIT_TYPE_PATH.equals(editType)) {
      if (!value.matches("^([a-zA-Z]:/|//|/)(?:[^/:]+(?:/[^/:]+)*)?$")
          || value.matches(".*[\\\\<>\"|?*].*")) {
        BizException.throwException("配置值必须为有效的路径");
      }
    } else if (SystemConfigKey.EDIT_TYPE_FILE_SIZE.equals(editType)) {
      if (!value.matches("\\d+")) {
        BizException.throwException("配置值必须为文件大小(字节)");
      }
    }
  }

}
