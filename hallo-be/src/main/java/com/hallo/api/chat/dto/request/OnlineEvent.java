package com.hallo.api.chat.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 上线事件（WebSocket 前端发送）
 *
 * @author caochi
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OnlineEvent {
  private String userUid;
}
