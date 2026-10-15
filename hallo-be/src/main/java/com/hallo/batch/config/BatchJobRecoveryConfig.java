package com.hallo.batch.config;

import java.util.List;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.hallo.batch.mapper.model.BatchJobDefinitionModel;
import com.hallo.batch.mapper.parameter.BatchJobDefinitionParam;
import com.hallo.batch.repository.BatchJobDefinitionRepository;
import com.hallo.batch.scheduler.BatchSchedulerManager;

import lombok.extern.slf4j.Slf4j;

/**
 * 应用启动时从数据库恢复批处理作业到内存调度器
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Slf4j
@Component
public class BatchJobRecoveryConfig {

  private final BatchSchedulerManager schedulerManager;
  private final BatchJobDefinitionRepository batchJobDefinitionRepository;

  public BatchJobRecoveryConfig(BatchSchedulerManager schedulerManager,
          BatchJobDefinitionRepository batchJobDefinitionRepository) {
    this.schedulerManager = schedulerManager;
    this.batchJobDefinitionRepository = batchJobDefinitionRepository;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    log.info("开始恢复作业到内存调度器...");
    BatchJobDefinitionParam param = new BatchJobDefinitionParam();
    param.setStatus("ACTIVE");
    List<BatchJobDefinitionModel> definitions = batchJobDefinitionRepository.getList(param);

    int restored = 0;
    for (BatchJobDefinitionModel def : definitions) {
      try {
        schedulerManager.register(def);
        restored++;
      } catch (Exception e) {
        log.error("恢复作业失败，系统启动终止: jobName={}", def.getJobName(), e);
        throw new IllegalStateException("恢复作业失败: " + def.getJobName(), e);
      }
    }

    log.info("作业恢复完成: 活跃={}", restored);
  }
}
