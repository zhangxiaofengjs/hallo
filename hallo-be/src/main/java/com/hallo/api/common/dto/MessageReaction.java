package com.hallo.api.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 消息表情反应计数：某条消息上某种表情的数量
 *
 * @author zhangxiaofeng
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MessageReaction {
  /** 表情（如 👍） */
  private String reaction;
  /** 该表情的反应人数 */
  private Integer count;
  /** 当前登录用户是否点过该表情 */
  private Boolean mine;
}
