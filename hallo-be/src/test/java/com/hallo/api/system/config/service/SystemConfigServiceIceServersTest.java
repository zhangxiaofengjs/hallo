package com.hallo.api.system.config.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.system.config.dto.response.IceServerConfig;

class SystemConfigServiceIceServersTest {
  private static final String ICE_SERVERS_KEY = "webrtc.ice-servers";

  private SystemConfigRepository systemConfigRepository;
  private SystemConfigService systemConfigService;

  @BeforeEach
  void setUp() {
    systemConfigRepository = mock(SystemConfigRepository.class);
    systemConfigService = new SystemConfigService(systemConfigRepository, null, null, null, null, null);
  }

  /** 只有 webrtc.ice-servers 有值，其余配置键返回空串 */
  private List<String> iceServersOf(String configValue) {
    when(systemConfigRepository.getValue(anyString(), anyString()))
        .thenAnswer(invocation -> ICE_SERVERS_KEY.equals(invocation.getArgument(0)) ? configValue : "");
    return systemConfigService.getIceServers().stream().map(SystemConfigServiceIceServersTest::describe).toList();
  }

  /** urls|username|credential */
  private static String describe(IceServerConfig server) {
    return server.urls() + "|" + server.username() + "|" + server.credential();
  }

  @Test
  void noPrefixWithCredentialExpandsToStunAndTurnUdpTcp() {
    assertEquals(
        List.of(
            "stun:10.16.1.128:3478|null|null",
            "turn:10.16.1.128:3478?transport=udp|hallo|pass",
            "turn:10.16.1.128:3478?transport=tcp|hallo|pass"),
        iceServersOf("10.16.1.128:3478@hallo:pass"));
  }

  @Test
  void noPrefixWithoutCredentialExpandsToTurnWithoutCredential() {
    assertEquals(
        List.of(
            "stun:10.16.1.128:3478|null|null",
            "turn:10.16.1.128:3478?transport=udp|null|null",
            "turn:10.16.1.128:3478?transport=tcp|null|null"),
        iceServersOf("10.16.1.128:3478"));
  }

  @Test
  void emptyCredentialPartIsTreatedAsNoCredential() {
    List<String> noCredentials = List.of(
        "stun:10.16.1.128:3478|null|null",
        "turn:10.16.1.128:3478?transport=udp|null|null",
        "turn:10.16.1.128:3478?transport=tcp|null|null");
    assertEquals(noCredentials, iceServersOf("10.16.1.128:3478@"));
    assertEquals(noCredentials, iceServersOf("10.16.1.128:3478@hallo:"));
  }

  @Test
  void credentialKeepsColonAndAtSigns() {
    assertEquals(
        List.of(
            "stun:10.16.1.128:3478|null|null",
            "turn:10.16.1.128:3478?transport=udp|hallo|a:b@c",
            "turn:10.16.1.128:3478?transport=tcp|hallo|a:b@c"),
        iceServersOf("10.16.1.128:3478@hallo:a:b@c"));
  }

  @Test
  void multipleServersKeepOwnCredentialsAndLineOrder() {
    assertEquals(
        List.of(
            "stun:10.16.1.128:3478|null|null",
            "turn:10.16.1.128:3478?transport=udp|a|pa",
            "turn:10.16.1.128:3478?transport=tcp|a|pa",
            "stun:9.9.9.9:3478|null|null",
            "turn:9.9.9.9:3478?transport=udp|b|pb",
            "turn:9.9.9.9:3478?transport=tcp|b|pb"),
        iceServersOf("10.16.1.128:3478@a:pa\n9.9.9.9:3478@b:pb"));
  }

  @Test
  void explicitStunPrefixEmitsOnlyStun() {
    assertEquals(
        List.of("stun:stun.l.google.com:19302|null|null"),
        iceServersOf("stun:stun.l.google.com:19302"));
  }

  @Test
  void explicitStunIgnoresCredential() {
    assertEquals(
        List.of("stun:1.2.3.4:3478|null|null"),
        iceServersOf("stun:1.2.3.4:3478@hallo:pass"));
  }

  @Test
  void explicitTurnPrefixExpandsUdpAndTcp() {
    assertEquals(
        List.of(
            "turn:10.16.1.128:3478?transport=udp|hallo|pass",
            "turn:10.16.1.128:3478?transport=tcp|hallo|pass"),
        iceServersOf("turn:10.16.1.128:3478@hallo:pass"));
  }

  @Test
  void explicitTurnTransportEmitsSingleEntry() {
    assertEquals(
        List.of("turn:10.16.1.128:3478?transport=tcp|hallo|pass"),
        iceServersOf("turn:10.16.1.128:3478?transport=tcp@hallo:pass"));
  }

  @Test
  void turnsPrefixIsPassedThrough() {
    assertEquals(
        List.of("turns:10.16.1.128:5349|hallo|pass"),
        iceServersOf("turns:10.16.1.128:5349@hallo:pass"));
  }

  @Test
  void blankLinesAndCommentsAreIgnored() {
    assertEquals(
        List.of("stun:stun.l.google.com:19302|null|null"),
        iceServersOf("# 本地 coturn\n\nstun:stun.l.google.com:19302\n   \n"));
  }

  @Test
  void windowsLineBreaksAreSplit() {
    assertEquals(
        List.of(
            "stun:a.example.com:3478|null|null",
            "stun:b.example.com:3478|null|null"),
        iceServersOf("stun:a.example.com:3478\r\nstun:b.example.com:3478"));
  }

  @Test
  void unconfiguredReturnsEmptyList() {
    assertEquals(List.of(), iceServersOf(""));
  }
}
