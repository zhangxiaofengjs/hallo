package com.hallo.api.system.space.dto.response;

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
  /** 占用文件空间(字节)，定时任务回填，非实时 */
  private Long usedFileBytes;
  /** 占用表空间估算(字节)，定时任务回填，非实时 */
  private Long usedDbBytes;
  private Boolean locked;
  /** 关联人员数目 */
  private Integer memberCount;
  /** 当前登录人在该空间的角色（可为空） */
  private SpaceRoleType myRole;
}
