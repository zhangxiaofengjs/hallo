package com.hallo.api.schedule.job;

import java.util.List;

import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;

import com.hallo.api.common.constants.SystemConfigDefault;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.schedule.mapper.SpaceUsageStatMapper;
import com.hallo.api.schedule.mapper.model.SpaceNotifyUserModel;
import com.hallo.api.schedule.mapper.model.SpaceQuotaWarningModel;
import com.hallo.api.schedule.notify.SpaceQuotaNotifier;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.job.BatchJobParam;

/**
 * 空间用量统计作业：每周一 01:00 汇总各空间的文件占用与表占用估算，回填 t_space 的
 * c_used_file_bytes / c_used_db_bytes；随后对用量达到阈值的空间，以 hallobot 私聊通知
 * 空间拥有者/管理员与全局管理员。
 *
 * <p>
 * 定义数据在 t_batch_job_definitions（jobName=SPACE_USAGE_STAT，jobGroup=SPACE），
 * 应用启动时由 {@code BatchJobRecoveryConfig} 按定义表反射注册。统计 SQL 与作业同在
 * api/schedule 模块内，不引用其它业务层。
 *
 * @author zhangxiaofeng
 * @create 2026年10月28日
 */
public class SpaceUsageStatJob extends BaseBatchJob<BatchJobParam> {

  @Autowired
  private SpaceUsageStatMapper spaceUsageStatMapper;

  @Autowired
  private SystemConfigRepository systemConfigRepository;

  @Autowired
  private SpaceQuotaNotifier spaceQuotaNotifier;

  @Override
  protected void doExecute(JobExecutionContext context, BatchJobParam param) {
    int updated = spaceUsageStatMapper.refreshSpaceUsage();

    int warnPercent = systemConfigRepository.getValue(SystemConfigKey.SPACE_QUOTA_WARN_PERCENT.getKey(),
        SystemConfigDefault.SPACE_QUOTA_WARN_PERCENT);
    long defaultQuotaBytes = systemConfigRepository.getValue(
        SystemConfigKey.SPACE_DEFAULT_QUOTA_BYTES.getKey(),
        SystemConfigDefault.SPACE_DEFAULT_QUOTA_BYTES);
    List<SpaceQuotaWarningModel> warnings = spaceUsageStatMapper
        .getQuotaWarnings(warnPercent, defaultQuotaBytes);
    for (SpaceQuotaWarningModel warning : warnings) {
      List<SpaceNotifyUserModel> users = spaceUsageStatMapper.getNotifyUsers(warning.getSpaceId());
      spaceQuotaNotifier.notifySpace(warning, users, warnPercent);
    }
    log.info("空间用量统计完成: 更新空间数={}, 超阈值空间数={}, 告警阈值={}%", updated, warnings.size(),
        warnPercent);
  }
}
