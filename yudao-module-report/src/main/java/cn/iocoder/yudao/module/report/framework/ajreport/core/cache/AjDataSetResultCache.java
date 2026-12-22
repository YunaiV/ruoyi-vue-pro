package cn.iocoder.yudao.module.report.framework.ajreport.core.cache;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * AJ 数据集结果缓存（AF.07）：按数据集的 cacheTime（秒）缓存取数结果，默认 0 不缓存；
 * 对应 AJ-Report Pro 的 report_data_set.cache_time（Pro 只有字段和「缓存时长，默认两分钟」的注释，公开取数链没有使用）
 *
 * 存储：当前节点内存，复用宿主 yudao-common 的 Guava Cache（同 CacheUtils），按总行数限容、最久未用淘汰。
 * 为什么不放 Redis？结果行里是 JDBC 返回的 Timestamp、BigDecimal、byte[] 等对象，经 JSON 序列化后类型会变（如时间变成数字），
 * 之后的大屏时间轴、Excel 单元格格式按类型处理，结果会和不走缓存时不同；
 * 多节点各自缓存时，键里带数据集、数据源的版本号和定义摘要（每次取数都从库里读），任一节点改动后其它节点同样取不到旧结果，
 * 不需要跨节点通知；本节点的 {@link #invalidateDataSet}、{@link #invalidateDataSource} 只是提前释放内存
 *
 * 键由调用方（AjDataSetServiceImpl）按租户、数据集版本与定义、数据源版本与配置、登录身份与登录用户变量、请求参数（含分页）、
 * 是否要求总数计算摘要，这里只按键存取；生效范围（哪些取数会走缓存）见 AjDataSetServiceImpl#buildResultCacheKey
 *
 * 存取都复制：调用方之后改动返回的行（如大屏按时间轴补点、Excel 展开）不会影响缓存里的结果，缓存的结果也不会被后来的取数改动
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AjDataSetResultCache {

    /**
     * 缓存配置：单条行数上限、总行数上限、时长上限，见 yudao.report.ajreport.cache
     */
    private final AjReportProperties.Cache properties;

    /**
     * 缓存：键 → 结果；按总行数（每条行数 + 1）限容，最久未用淘汰
     */
    private final Cache<String, Entry> cache;

    public AjDataSetResultCache(AjReportProperties properties) {
        this.properties = properties.getCache();
        this.cache = CacheBuilder.newBuilder()
                .maximumWeight(this.properties.getMaxTotalRows())
                .weigher((String key, Entry entry) -> entry.rows.size() + 1)
                // 各条按自己的时长过期（见 get），这里按上限兜底清理
                .expireAfterWrite(Math.max(this.properties.getMaxTtlSeconds(), 1), TimeUnit.SECONDS)
                .build();
    }

    /**
     * 实际生效的缓存时长：数据集配置的 cacheTime 与全局上限取小；任一为 0（或数据集为空）时不缓存
     *
     * @param cacheTime 数据集配置的缓存时长，单位：秒
     * @return 缓存时长，单位：秒；0 表示不缓存
     */
    public int getTtlSeconds(Integer cacheTime) {
        if (cacheTime == null || cacheTime <= 0 || properties.getMaxTtlSeconds() <= 0) {
            return 0;
        }
        return Math.min(cacheTime, properties.getMaxTtlSeconds());
    }

    /**
     * 取缓存的结果
     *
     * @param key 键
     * @return 结果的副本；没有或已过期时为 null
     */
    public PageResult<JSONObject> get(String key) {
        // 1. 查找：没有缓存时返回 null
        Entry entry = cache.getIfPresent(key);
        if (entry == null) {
            return null;
        }
        // 2. 已过各条自己的时长（Guava 只按上限统一过期）时移除，按没有缓存处理
        if (System.nanoTime() - entry.expireAt >= 0) {
            cache.invalidate(key);
            return null;
        }
        // 3. 返回副本：调用方改动返回的行不影响缓存
        return new PageResult<>(copyRows(entry.rows), entry.total);
    }

    /**
     * 缓存结果：行数超过 max-entry-rows 时不缓存
     *
     * @param key          键
     * @param dataSetId    数据集编号，用于数据集改动时释放
     * @param dataSourceId 数据源编号，用于数据源改动时释放
     * @param ttlSeconds   缓存时长，见 {@link #getTtlSeconds(Integer)}
     * @param result       结果，存入副本
     */
    public void put(String key, Long dataSetId, Long dataSourceId, int ttlSeconds, PageResult<JSONObject> result) {
        // 1. 不缓存：时长为 0，或没有结果
        if (ttlSeconds <= 0 || result == null) {
            return;
        }
        // 2. 行数超过单条上限时不缓存，避免一条大结果挤掉其它缓存
        List<JSONObject> rows = result.getList() == null ? Collections.emptyList() : result.getList();
        if (rows.size() > properties.getMaxEntryRows()) {
            log.debug("[put][数据集({}) 结果行数({}) 超过 max-entry-rows，不缓存]", dataSetId, rows.size());
            return;
        }
        // 3. 存入副本：过期时刻按本条的时长计算；调用方之后改动结果不影响缓存
        long expireAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(ttlSeconds);
        Entry entry = new Entry(dataSetId, dataSourceId, expireAt, copyRows(rows), result.getTotal());
        cache.put(key, entry);
    }

    /**
     * 数据集修改、删除后释放它的缓存
     */
    public void invalidateDataSet(Long dataSetId) {
        cache.asMap().values().removeIf(entry -> ObjUtil.equals(entry.dataSetId, dataSetId));
    }

    /**
     * 数据源修改、删除后释放引用它的数据集的缓存
     */
    public void invalidateDataSource(Long dataSourceId) {
        cache.asMap().values().removeIf(entry -> ObjUtil.equals(entry.dataSourceId, dataSourceId));
    }

    /**
     * 释放全部缓存，用于测试、运维
     */
    public void invalidateAll() {
        cache.invalidateAll();
    }

    /**
     * 当前缓存的条数，用于测试
     */
    public long size() {
        cache.cleanUp();
        return cache.size();
    }

    private static List<JSONObject> copyRows(List<JSONObject> rows) {
        List<JSONObject> copy = new ArrayList<>(rows.size());
        for (JSONObject row : rows) {
            copy.add(row == null ? null : (JSONObject) copyValue(row));
        }
        return copy;
    }

    /**
     * 复制一个值：对象、数组逐层复制，Date（含 Timestamp）、byte[] 复制，其余（字符串、数字等不可变值）原样
     */
    @SuppressWarnings("unchecked")
    private static Object copyValue(Object value) {
        if (value instanceof Map) {
            Map<String, Object> map = new LinkedHashMap<>();
            ((Map<Object, Object>) value).forEach((k, v) -> map.put(k == null ? null : k.toString(), copyValue(v)));
            return value instanceof JSONObject ? new JSONObject(map) : map;
        }
        if (value instanceof List) {
            List<Object> list = new ArrayList<>(((List<?>) value).size());
            ((List<?>) value).forEach(item -> list.add(copyValue(item)));
            return value instanceof JSONArray ? new JSONArray(list) : list;
        }
        if (value instanceof byte[]) {
            return ((byte[]) value).clone();
        }
        if (value instanceof Date) {
            return ((Date) value).clone();
        }
        return value;
    }

    /**
     * 缓存的一条结果
     */
    @AllArgsConstructor
    private static final class Entry {

        /**
         * 数据集编号，数据集改动时按它释放
         */
        private final Long dataSetId;
        /**
         * 数据源编号，数据源改动时按它释放
         */
        private final Long dataSourceId;
        /**
         * 过期时刻，System.nanoTime()
         */
        private final long expireAt;
        /**
         * 结果行的副本
         */
        private final List<JSONObject> rows;
        /**
         * 总数
         */
        private final Long total;

    }

}
