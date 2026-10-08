package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.ScreenShareRepositoryModel;
import com.hallo.api.shared.mapper.parameter.ScreenShareRepositoryParam;

/**
 * 屏幕分享记录 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Mapper
public interface ScreenShareRepositoryMapper {
  /**
   * 动态条件查询分享记录。
   */
  List<ScreenShareRepositoryModel> getList(ScreenShareRepositoryParam param);

  /** 插入分享记录，回填自增主键 */
  int add(ScreenShareRepositoryModel model);

  /**
   * 更新分享记录，按 uid 更新可变字段。
   */
  int update(ScreenShareRepositoryModel model);

}
