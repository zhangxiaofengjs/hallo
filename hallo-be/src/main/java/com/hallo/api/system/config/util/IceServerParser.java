package com.hallo.api.system.config.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hallo.api.system.config.dto.response.IceServerConfig;

/**
 * 解析管理后台「通话设置」的多行 ICE 服务器配置，组装成浏览器 RTCPeerConnection 的 iceServers。
 *
 * <p>
 * 每行格式：{@code [scheme:]host:port[?transport=udp|tcp][@username:password]}
 * <ul>
 * <li>无 scheme：同时生成 {@code stun:} 与 {@code turn:?transport=udp/tcp} 三条</li>
 * <li>{@code stun:}：只生成 STUN 一条（STUN 不参与鉴权，@ 后面的凭据忽略）</li>
 * <li>{@code turn:}：未写 transport 时展开 udp + tcp 两条；写了则原样一条</li>
 * <li>{@code turns:}：TLS，原样一条</li>
 * <li>凭据：第一个 @ 切分地址与凭据，凭据里第一个 : 前是用户名、之后全部是密码（可含 : 与 @）；
 * 用户名或密码为空视为该服务器没有凭据</li>
 * <li>空行与 # 开头的行忽略（可写注释）</li>
 * </ul>
 */
public final class IceServerParser {

  private static final String SCHEME_STUN = "stun:";
  private static final String SCHEME_TURN = "turn:";
  private static final String SCHEME_TURNS = "turns:";
  private static final String TRANSPORT_PARAM = "transport=";

  private IceServerParser() {
  }

  /**
   * @param raw 配置原文（多行），为空时返回空列表
   * @return 按配置行顺序展开的 ICE 服务器列表
   */
  public static List<IceServerConfig> parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }
    List<IceServerConfig> servers = new ArrayList<>();
    for (String line : raw.lines().toList()) {
      String trimmed = line.trim();
      if (trimmed.isEmpty() || trimmed.startsWith("#")) {
        continue;
      }
      appendLine(servers, trimmed);
    }
    return servers;
  }

  private static void appendLine(List<IceServerConfig> servers, String line) {
    int at = line.indexOf('@');
    String address = at < 0 ? line : line.substring(0, at);
    String username = null;
    String credential = null;
    if (at >= 0) {
      String[] parts = splitCredential(line.substring(at + 1));
      username = parts[0];
      credential = parts[1];
    }

    String lower = address.toLowerCase(Locale.ROOT);
    if (lower.startsWith(SCHEME_STUN)) {
      servers.add(IceServerConfig.stun("stun:" + address.substring(SCHEME_STUN.length())));
    } else if (lower.startsWith(SCHEME_TURNS)) {
      servers.add(IceServerConfig.turn("turns:" + address.substring(SCHEME_TURNS.length()), username,
          credential));
    } else if (lower.startsWith(SCHEME_TURN)) {
      String turnAddress = address.substring(SCHEME_TURN.length());
      if (turnAddress.contains(TRANSPORT_PARAM)) {
        servers.add(IceServerConfig.turn("turn:" + turnAddress, username, credential));
      } else {
        servers.add(IceServerConfig.turn("turn:" + turnAddress + "?transport=udp", username, credential));
        servers.add(IceServerConfig.turn("turn:" + turnAddress + "?transport=tcp", username, credential));
      }
    } else if (!address.isBlank()) {
      servers.add(IceServerConfig.stun("stun:" + address));
      servers.add(IceServerConfig.turn("turn:" + address + "?transport=udp", username, credential));
      servers.add(IceServerConfig.turn("turn:" + address + "?transport=tcp", username, credential));
    }
  }

  /**
   * 切分 @ 后面的凭据：用户名与密码任一为空都视为没有凭据（TURN 少任一项都无法鉴权）
   *
   * @return [username, credential]，无凭据时为 [null, null]
   */
  private static String[] splitCredential(String credentialPart) {
    int colon = credentialPart.indexOf(':');
    String username = (colon < 0 ? credentialPart : credentialPart.substring(0, colon)).trim();
    String credential = colon < 0 ? "" : credentialPart.substring(colon + 1);
    if (username.isEmpty() || credential.isEmpty()) {
      return new String[] { null, null };
    }
    return new String[] { username, credential };
  }
}
