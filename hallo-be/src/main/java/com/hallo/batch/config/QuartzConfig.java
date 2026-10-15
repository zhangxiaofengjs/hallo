package com.hallo.batch.config;

import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.quartz.SchedulerFactoryBean;

/**
 * Quartz 调度器配置。
 * 使用内存 RAMJobStore：作业定义持久化在 t_batch_job_definitions，
 * 应用启动时由 {@link BatchJobRecoveryConfig} 重新注册到内存调度器，无需 Quartz JDBC 存储表。
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Configuration
public class QuartzConfig {

  @Bean
  public SchedulerFactoryBean schedulerFactoryBean(AutowireCapableBeanFactory beanFactory) {
    SchedulerFactoryBean factoryBean = new SchedulerFactoryBean();
    // 重启后重新注册同名作业时覆盖旧定义
    factoryBean.setOverwriteExistingJobs(true);
    // 作业实例交由 Spring 装配，否则作业类中的 @Autowired 字段为空
    factoryBean.setJobFactory(new AutowireCapableJobFactory(beanFactory));
    return factoryBean;
  }
}
