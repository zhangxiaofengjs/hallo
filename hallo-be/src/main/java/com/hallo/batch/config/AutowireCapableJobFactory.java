package com.hallo.batch.config;

import org.quartz.spi.TriggerFiredBundle;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.scheduling.quartz.SpringBeanJobFactory;

/**
 * 可注入的 Quartz JobFactory。
 *
 * <p>Spring 的 SchedulerFactoryBean 未显式设置 JobFactory 时使用 AdaptableJobFactory，
 * 仅做 Constructor.newInstance，作业类里的 {@code @Autowired} 不会生效；
 * 这里改为把作业实例交给 Spring 装配。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public class AutowireCapableJobFactory extends SpringBeanJobFactory {

  private final AutowireCapableBeanFactory beanFactory;

  public AutowireCapableJobFactory(AutowireCapableBeanFactory beanFactory) {
    this.beanFactory = beanFactory;
  }

  @Override
  protected Object createJobInstance(TriggerFiredBundle bundle) throws Exception {
    Object job = super.createJobInstance(bundle);
    beanFactory.autowireBean(job);
    return job;
  }
}
