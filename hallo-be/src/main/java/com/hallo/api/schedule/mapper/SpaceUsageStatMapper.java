package com.hallo.api.schedule.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.schedule.mapper.model.SpaceNotifyUserModel;
import com.hallo.api.schedule.mapper.model.SpaceQuotaWarningModel;

/**
 * 空间用量统计：按空间汇总文件占用与表占用估算，回填 t_space；并查询超阈值空间与告警接收人。
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
@Mapper
public interface SpaceUsageStatMapper {

  /**
   * 全量重算所有空间的用量并回填 t_space。
   *
   * <p>
   * 文件占用 = SUM(t_file.c_file_size) 按空间聚合；表占用 = 各空间业务表行数占比分摊该表的
   * 物理大小（pg_total_relation_size，含索引与 TOAST），非精确值。没有数据的空间回填 0。
   *
   * @return 更新的空间数
   */
  @Options(timeout = 600)
  int refreshSpaceUsage();

  /**
   * 查询用量达到告警阈值的空间。
   *
   * @param warnPercent 告警阈值（百分比）
   * @param defaultQuotaBytes 单空间配额为空时使用的全局默认配额
   * @return 超阈值空间（按空间主键升序）
   */
  List<SpaceQuotaWarningModel> getQuotaWarnings(@Param("warnPercent") int warnPercent,
      @Param("defaultQuotaBytes") long defaultQuotaBytes);

  /**
   * 查询某空间的告警接收人：空间拥有者/管理员 + 全局管理员（均为该空间成员，排除已注销用户）。
   *
   * <p>
   * 消息按空间隔离，非成员的全局管理员收不到私聊，改由后台「空间管理」页的用量告警列展示。
   *
   * @param spaceId 空间主键
   * @return 接收人
   */
  List<SpaceNotifyUserModel> getNotifyUsers(@Param("spaceId") Long spaceId);
}
