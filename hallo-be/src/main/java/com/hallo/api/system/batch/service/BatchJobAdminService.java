package com.hallo.api.system.batch.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.quartz.SchedulerException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.system.batch.controller.response.BatchJobAdminResponse;
import com.hallo.api.system.batch.controller.response.BatchJobExecutionInfo;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.job.BatchJobParam;
import com.hallo.batch.mapper.model.BatchJobDefinitionModel;
import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.mapper.parameter.BatchJobDefinitionParam;
import com.hallo.batch.mapper.parameter.BatchJobExecutionLogParam;
import com.hallo.batch.repository.BatchJobDefinitionRepository;
import com.hallo.batch.repository.BatchJobExecutionLogRepository;
import com.hallo.batch.scheduler.BatchSchedulerManager;
import com.hallo.batch.scheduler.RegisteredJobInfo;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 后台计划任务管理服务 — 合并定义表任务与调度器中动态加入的任务
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BatchJobAdminService {

  private final BatchSchedulerManager schedulerManager;
  private final BatchJobDefinitionRepository batchJobDefinitionRepository;
  private final BatchJobExecutionLogRepository batchJobExecutionLogRepository;

  /**
   * 获取后台任务列表：定义表任务 + 调度器中动态加入的任务
   *
   * @param includeUserTask 是否包含用户计划任务（USER_TASK 分组的动态作业）
   */
  public List<BatchJobAdminResponse> listJobs(boolean includeUserTask) {
    SecurityContext.requireAdmin();
    List<RegisteredJobInfo> registeredJobs;
    try {
      registeredJobs = schedulerManager.listRegisteredJobs();
    } catch (SchedulerException e) {
      log.error("枚举调度器作业失败", e);
      throw new BizException("获取任务列表失败: " + e.getMessage());
    }

    List<BatchJobAdminResponse> list = new ArrayList<>();

    // 1. 定义表任务（含未注册到调度器的停用/手动任务）
    for (BatchJobDefinitionModel def : batchJobDefinitionRepository.getList(new BatchJobDefinitionParam())) {
      list.add(BatchJobAdminResponse.builder()
              .id(def.getId())
              .jobName(def.getJobName())
              .jobGroup(def.getJobGroup())
              .jobClass(def.getJobClass())
              .description(def.getDescription())
              .cronExpression(def.getCronExpression())
              .source("DEFINITION")
              .status(def.getStatus())
              .enabled("ACTIVE".equals(def.getStatus()))
              .registered(false)
              .build());
    }

    // 2. 调度器中已注册任务——若与定义表匹配则补充调度信息，否则作为动态任务
    for (RegisteredJobInfo info : registeredJobs) {
      // 用户计划任务（api/schedule）直接注册在 USER_TASK 分组下，默认不在后台任务管理里显示
      if (!includeUserTask && HalloConstants.USER_TASK_JOB_GROUP.equals(info.getJobGroup())) {
        continue;
      }
      BatchJobAdminResponse response = list.stream()
              .filter(r -> Objects.equals(r.getJobName(), info.getJobName())
                      && Objects.equals(r.getJobGroup(), info.getJobGroup()))
              .findFirst()
              .orElse(null);
      if (response == null) {
        // 定义表中不存在：作为动态加入的任务
        response = BatchJobAdminResponse.builder()
                .jobName(info.getJobName())
                .jobGroup(info.getJobGroup())
                .jobClass(info.getJobClass())
                .description(info.getDescription())
                .cronExpression(info.getCronExpression())
                .source("DYNAMIC")
                .enabled(!info.isPaused())
                .build();
        list.add(response);
      }
      response.setRegistered(true);
      response.setNextFireTime(info.getNextFireTime());
      if (info.getCronExpression() != null) {
        response.setCronExpression(info.getCronExpression());
      }
      if (info.getDescription() != null && "DYNAMIC".equals(response.getSource())) {
        response.setDescription(info.getDescription());
      }
    }

    // 一次取回全部作业的最近一次执行（每个作业一条），在内存里回填，避免逐个作业查一次
    List<BatchJobExecutionLogModel> latestLogs =
        batchJobExecutionLogRepository.getList(new BatchJobExecutionLogParam());
    for (BatchJobAdminResponse response : list) {
      BatchJobExecutionLogModel logModel = latestLogs.stream()
              .filter(log -> Objects.equals(log.getJobName(), response.getJobName())
                      && Objects.equals(log.getJobGroup(), response.getJobGroup()))
              .findFirst()
              .orElse(null);
      if (logModel != null) {
        response.setLastExecution(BatchJobExecutionInfo.builder()
                .status(logModel.getStatus())
                .resultMessage(logModel.getResultMessage())
                .errorMessage(logModel.getErrorMessage())
                .startTime(logModel.getStartTime())
                .endTime(logModel.getEndTime())
                .durationMs(logModel.getDurationMs())
                .triggeredBy(logModel.getTriggeredBy())
                .build());
      }
    }
    list.sort((a, b) -> {
      if (!a.getSource().equals(b.getSource())) {
        return "DEFINITION".equals(a.getSource()) ? -1 : 1;
      }
      return a.getJobName().compareTo(b.getJobName());
    });
    return list;
  }

  /**
   * 启用/停用任务（仅限定义表任务；动态任务不支持启停）
   */
  @Transactional
  public void setEnabled(String jobName, String jobGroup, boolean enabled) {
    SecurityContext.requireAdmin();
    BatchJobDefinitionModel definition = findDefinition(jobName, jobGroup);
    if (definition == null) {
      throw new BizException("动态任务不支持手动启停: " + jobName);
    }
    try {
      if (BatchSchedulerManager.hasCron(definition)) {
        if (enabled) {
          if (schedulerManager.checkExists(definition)) {
            if (schedulerManager.getTriggerCount(definition) > 0) {
              schedulerManager.resumeTrigger(definition);
            } else {
              // 无触发器的持久作业（如手动触发时注册的）：删除后重新注册
              schedulerManager.deleteJob(definition);
              schedulerManager.register(definition);
            }
          } else {
            schedulerManager.register(definition);
          }
        } else {
          if (schedulerManager.checkExists(definition)
                  && schedulerManager.getTriggerCount(definition) > 0) {
            schedulerManager.pauseTrigger(definition);
          }
        }
      }
      definition.setStatus(enabled ? "ACTIVE" : "UNACTIVE");
      definition.setUpdatedUserId(SecurityContext.getUserId());
      batchJobDefinitionRepository.update(definition);
      log.info("后台任务状态更新: jobName={}, jobGroup={}, enabled={}", jobName, jobGroup, enabled);
    } catch (SchedulerException e) {
      throw new BizException("任务状态更新失败: " + e.getMessage());
    } catch (Exception e) {
      log.error("任务状态更新失败: jobName={}, jobGroup={}", jobName, jobGroup, e);
      throw new BizException("任务状态更新失败: " + e.getMessage());
    }
  }

  /**
   * 更新定义表任务的 Cron 表达式（动态任务不支持）
   */
  @Transactional
  public void updateCron(String jobName, String jobGroup, String cronExpression) {
    SecurityContext.requireAdmin();
    BatchJobDefinitionModel definition = findDefinition(jobName, jobGroup);
    if (definition == null) {
      throw new BizException("动态任务不支持修改 Cron: " + jobName);
    }
    String cron = cronExpression == null ? "" : cronExpression.trim();
    // 校验表达式合法性（空表示仅手动触发，跳过校验）
    if (!cron.isEmpty()) {
      try {
        schedulerManager.validateCron(cron);
      } catch (Exception e) {
        throw new BizException("Cron 表达式不合法: " + cron);
      }
    }
    try {
      // 已在调度器注册时先移除，再按新表达式重新注册
      if (schedulerManager.checkExists(definition)) {
        schedulerManager.deleteJob(definition);
      }
      definition.setCronExpression(cron.isEmpty() ? null : cron);
      definition.setUpdatedUserId(SecurityContext.getUserId());
      batchJobDefinitionRepository.update(definition);
      if ("ACTIVE".equals(definition.getStatus()) && BatchSchedulerManager.hasCron(definition)) {
        schedulerManager.register(definition);
      }
      log.info("后台任务 Cron 更新: jobName={}, jobGroup={}, cron={}", jobName, jobGroup, cron);
    } catch (SchedulerException e) {
      throw new BizException("任务 Cron 更新失败: " + e.getMessage());
    } catch (Exception e) {
      log.error("任务 Cron 更新失败: jobName={}, jobGroup={}", jobName, jobGroup, e);
      throw new BizException("任务 Cron 更新失败: " + e.getMessage());
    }
  }

  /**
   * 手动触发任务执行（定义表任务与动态任务均支持）
   */
  public void triggerNow(String jobName, String jobGroup) {
    SecurityContext.requireAdmin();
    BatchJobDefinitionModel definition = findDefinition(jobName, jobGroup);
    try {
      if (definition != null) {
        if (!schedulerManager.checkExists(definition)) {
          boolean active = "ACTIVE".equals(definition.getStatus());
          if (!active && BatchSchedulerManager.hasCron(definition)) {
            // 停用任务手动触发：仅注册为可手动触发的持久作业，不挂 Cron 触发器
            String cron = definition.getCronExpression();
            definition.setCronExpression(null);
            try {
              schedulerManager.register(definition);
            } finally {
              definition.setCronExpression(cron);
            }
          } else {
            schedulerManager.register(definition);
          }
        }
        BatchJobParam param = new BatchJobParam();
        param.setManual(true);
        param.setUserId(SecurityContext.getUserId());
        org.quartz.JobDataMap dataMap = schedulerManager.buildJobDataMap(definition);
        dataMap.put(BaseBatchJob.KEY_PARAM, param);
        schedulerManager.triggerJob(definition, dataMap);
      } else {
        schedulerManager.triggerRegisteredJob(jobName, jobGroup);
      }
      log.info("后台任务手动触发: jobName={}, jobGroup={}, userId={}", jobName, jobGroup, SecurityContext.getUserId());
    } catch (SchedulerException e) {
      log.error("任务手动触发失败: jobName={}, jobGroup={}", jobName, jobGroup, e);
      throw new BizException("任务手动触发失败: " + e.getMessage());
    } catch (Exception e) {
      log.error("任务手动触发失败: jobName={}, jobGroup={}", jobName, jobGroup, e);
      throw new BizException("任务手动触发失败: " + e.getMessage());
    }
  }

  // ==================== 私有辅助 ====================

  /**
   * 按作业名称 + 分组查询定义表中的单个定义，不存在返回 null
   */
  private BatchJobDefinitionModel findDefinition(String jobName, String jobGroup) {
    BatchJobDefinitionParam param = new BatchJobDefinitionParam();
    param.setJobName(jobName);
    param.setJobGroup(jobGroup);
    List<BatchJobDefinitionModel> list = batchJobDefinitionRepository.getList(param);
    return list.isEmpty() ? null : list.get(0);
  }
}
