package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 图片消息片段
 *
 * @author shenshijia
 * @date 2026/08/05
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("image")
public class ImageSegment extends MessageSegment {

    private String fileUid;

    /** 文件访问URL（由服务端补充） */
    private String url;

    /** 文件名 */
    private String fileName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** MIME 类型 */
    private String mimeType;

    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.IMAGE;
    }
}
