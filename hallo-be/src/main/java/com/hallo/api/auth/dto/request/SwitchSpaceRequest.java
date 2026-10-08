package com.hallo.api.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SwitchSpaceRequest {
  @NotBlank(message = "空间不能为空")
  private String spaceUid;

  /** 发起切换的 WS 会话 id（客户端握手时自生成）；连接已死时为空，后端跳过会话翻转 */
  private String wsSessionId;
}
