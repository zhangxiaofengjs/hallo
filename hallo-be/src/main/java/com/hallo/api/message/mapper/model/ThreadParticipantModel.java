package com.hallo.api.message.mapper.model;

import lombok.Data;

/**
 * 根消息最近回复参与者行（按最近回复 c_id 倒序，每消息列最多 3 行）
 */
@Data
public class ThreadParticipantModel {
  private Long rootId;
  private Long userId;
  private String uid;
  private String nickname;
  private String avatar;
}
