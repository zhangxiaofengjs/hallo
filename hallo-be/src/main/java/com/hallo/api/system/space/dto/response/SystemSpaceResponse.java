package com.hallo.api.system.space.dto.response;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SystemSpaceResponse {
  private Long spaceId;
  private String spaceUid;
  private String name;
  private String avatar;
  private String description;
  /** 分配空间大小(字节)，NULL=用全局默认 */
  private Long quotaBytes;
  /** 生效配额(字节)：quotaBytes 为空时回退全局默认 */
  private Long effectiveQuotaBytes;
  /** 总占用(字节) = 文件 + 表 */
  private Long usedBytes;
  /** 占用文件空间(字节)，定时任务回填，非实时 */
  private Long usedFileBytes;
  /** 占用表空间估算(字节)，定时任务回填，非实时 */
  private Long usedDbBytes;
  /** 用量百分比（文件+表）/ 配额，配额为空或 0 时为 null */
  private Integer usagePercent;
  /** 是否达到空间用量告警阈值 */
  private Boolean quotaWarning;
  private Boolean locked;
  /** 空间邀请码：注册时填写后自动加入该空间 */
  private String inviteCode;
  /** 邀请码有效期截止时间 */
  private LocalDateTime inviteExpiresTime;
  /** 关联人员数目 */
  private Integer memberCount;
  /** 当前登录人在该空间的角色（可为空） */
  private SpaceRoleType myRole;
}
