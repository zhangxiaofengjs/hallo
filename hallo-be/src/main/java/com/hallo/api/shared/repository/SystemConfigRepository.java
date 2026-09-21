package com.hallo.api.shared.repository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.SystemConfigRepositoryMapper;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SystemConfigRepository {
  private final SystemConfigRepositoryMapper systemConfigRepositoryMapper;

  // 全量配置缓存（key → model）。首次读取时加载，配置更新时由 SystemConfigService 调 refresh() 失效。
  // volatile + 整体替换引用，保证多线程读到一致快照。
  private volatile Map<String, SystemConfigRepositoryModel> cache;

  private Map<String, SystemConfigRepositoryModel> cache() {
    Map<String, SystemConfigRepositoryModel> c = cache;
    if (c == null) {
      synchronized (this) {
        c = cache;
        if (c == null) {
          c = systemConfigRepositoryMapper.getSystemConfigList(null).stream()
              .collect(Collectors.toMap(SystemConfigRepositoryModel::getKey, Function.identity(), (a, b) -> a));
          cache = c;
        }
      }
    }
    return c;
  }

  /**
   * 失效配置缓存：写后调用，下次读取时重新加载
   */
  private void refresh() {
    cache = null;
  }

  /**
   * 按配置键查询系统配置
   *
   * @param key
   * @return
   */
  public SystemConfigRepositoryModel getByKey(String key) {
    return cache().get(key);
  }

  /**
   * 按 ID 查询系统配置
   *
   * @param id
   * @return
   */
  public SystemConfigRepositoryModel getById(Long id) {
    return cache().values().stream()
        .filter(m -> m.getId() != null && m.getId().equals(id))
        .findFirst()
        .orElse(null);
  }

  /**
   * 查询所有系统配置
   *
   * @return
   */
  public List<SystemConfigRepositoryModel> getAll() {
    return new ArrayList<>(cache().values());
  }

  /**
   * 更新系统配置
   *
   * @param model
   * @return
   */
  public int update(SystemConfigRepositoryModel model) {
    int rows = systemConfigRepositoryMapper.update(model);
    // 写后失效缓存，保证下次读取拿到最新值
    refresh();
    return rows;
  }

  /**
   * 按配置键查询配置值并解析为对应类型（String、Boolean、Integer、Long 四个重载）
   *
   * <p>配置缺失、值为空白或解析失败时返回默认值。
   *
   * @param key 配置键
   * @param defaultValue 默认值
   * @return 配置值或默认值
   */
  public String getValue(String key, String defaultValue) {
    return parseValue(key, defaultValue, Function.identity());
  }

  public Boolean getValue(String key, Boolean defaultValue) {
    return parseValue(key, defaultValue, Boolean::parseBoolean);
  }

  public Integer getValue(String key, Integer defaultValue) {
    return parseValue(key, defaultValue, Integer::parseInt);
  }

  public Long getValue(String key, Long defaultValue) {
    return parseValue(key, defaultValue, Long::parseLong);
  }

  /**
   * 按配置键查询逗号分隔的列表配置值
   *
   * @param key 配置键
   * @param defaultValue 默认值
   * @return 配置值列表或默认值
   */
  public List<String> getValue(String key, List<String> defaultValue) {
    return parseValue(key, defaultValue, v -> Arrays.stream(v.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toList());
  }

  private <T> T parseValue(String key, T defaultValue, Function<String, T> parser) {
    SystemConfigRepositoryModel model = cache().get(key);
    String value = model == null || model.getValue() == null ? "" : model.getValue().trim();
    if (value.isBlank()) {
      return defaultValue;
    }
    try {
      return parser.apply(value);
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }
}
