package com.hallo.api.screenshare.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.screenshare.mapper.model.ScreenShareModel;
import com.hallo.api.screenshare.mapper.parameter.ScreenShareParameter;

/**
 * 屏幕分享记录 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Mapper
public interface ScreenShareMapper {

  /** 插入分享记录，回填自增主键 */
  int add(ScreenShareModel model);

  /**
   * 动态条件查询分享记录。
   */
  List<ScreenShareModel> getList(ScreenShareParameter param);

  /**
   * 更新分享记录，按 uid 更新可变字段。
   */
  int update(ScreenShareModel model);

}