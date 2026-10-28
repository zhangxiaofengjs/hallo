package com.hallo.api.group.dto.response;

import java.util.List;

import lombok.Data;

/**
 * 群签到详情响应（摘要 + 已签/未签双列名单）
 *
 * @author wangyuqing
 * @date 2026/10/20
 */
@Data
public class GroupCheckinDetailResponse {
  private Long id;
  private String title;
  private String description;
  /** 截止时间（epoch 毫秒，可空） */
  private Long deadline;
  /** 0-进行中 1-已结束 */
  private Integer status;
  private String createdUserUid;
  private String createdUserNickname;
  private String createdUserAvatar;
  /** 当前登录人是否已签到 */
  private Boolean joined;
  /** 当前登录人是否发起人（可结束/催办） */
  private Boolean editable;
  private Integer completedCount;
  private Integer totalCount;
  /** 已签到成员（按签到时间升序） */
  private List<GroupCheckinUserResponse> signedUsers;
  /** 未签到成员 */
  private List<GroupCheckinUserResponse> unsignedUsers;
}
