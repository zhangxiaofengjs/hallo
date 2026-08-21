package com.hallo.fw.config;

import java.util.Properties;

import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import lombok.RequiredArgsConstructor;

/**
 * mybatis 配置类
 *
 * @author zhangxiaofeng
 * @create 2025年10月02日 14:48:45
 */
@Configuration
@MapperScan("com.hallo.**.mapper")
@RequiredArgsConstructor
public class MybatisConfig {
  private final DataSource dataSource;

  /**
   * 配置 SqlSessionFactory
   */
  @Bean
  public SqlSessionFactory sqlSessionFactory() throws Exception {
    SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
    factoryBean.setDataSource(dataSource);

    // 通过 setConfigurationProperties 设置 MyBatis 配置属性
    Properties properties = new Properties();
    // 开启驼峰命名转换
    properties.put("mapUnderscoreToCamelCase", "true");
    // 开启二级缓存
    properties.put("cacheEnabled", "true");
    // 开启延迟加载
    properties.put("lazyLoadingEnabled", "true");
    properties.put("aggressiveLazyLoading", "false");
    // 设置执行器类型
    properties.put("defaultExecutorType", "REUSE");
    // 设置超时时间
    properties.put("defaultStatementTimeout", "30");
    factoryBean.setConfigurationProperties(properties);

    // 自动扫描 TypeHandler，MyBatis 3.5+ 会通过 TypeReference 从泛型自动推导类型
    factoryBean.setTypeHandlersPackage("com.hallo.api.common.enums.typehandler");

    // 设置 mapper 文件位置
    PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    factoryBean.setMapperLocations(resolver.getResources("classpath*:mapper/**/*.xml"));

    return factoryBean.getObject();
  }
}
