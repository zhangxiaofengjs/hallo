package com.hallo.api.common.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.hallo.api.common.enums.MessageType;
import com.hallo.api.file.dto.FileInfo;

import lombok.Data;

/**
 * 消息模型
 *
 * @author zhangxiaofeng
 * @date 2025年10月02日 18:53:32
 */
@Data
public class Message {
  private Long id;

  // 客户端采集的临时ID
  private String uid;

  private User from;
  private User to;
  private MessageType messageType;
  private String content;
  private Long quoteId;
  private Integer status;
  private Integer read;

  /** 文件信息（messageType 为 IMAGE/FILE 时由服务端填充） */
  private FileInfo file;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private LocalDateTime timestamp;
}