package com.hallo.api.common.enums;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 文档节点类型：文件夹与文件条目共用一张树表。
 */
public enum DocumentNodeType {
  FOLDER(0, "文件夹"),
  FILE(1, "文件");

  private final Integer value;
  private final String name;

  DocumentNodeType(Integer value, String name) {
    this.value = value;
    this.name = name;
  }

  @JsonValue
  public Integer getValue() {
    return value;
  }

  public String getName() {
    return name;
  }

  public static DocumentNodeType fromValue(int value) {
    for (DocumentNodeType type : values()) {
      if (type.getValue().equals(value)) {
        return type;
      }
    }
    throw new IllegalArgumentException("Unknown DocumentNodeType: " + value);
  }
}
