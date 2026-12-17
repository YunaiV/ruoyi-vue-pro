package cn.iocoder.yudao.module.ai1.framework.ai.core.vector;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RuntimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简单的内存向量索引：余弦相似度的全量比对 + JSON 文件持久化
 *
 * 注意：仅适合本地测试、小数据量使用，生产建议使用 Qdrant、Milvus 等向量库
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSimpleVectorIndex {

    /**
     * 定时持久化的间隔
     */
    private static final Duration SAVE_INTERVAL = Duration.ofMinutes(1);

    /**
     * 索引项，key 为文档编号
     */
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    /**
     * 持久化文件；为空时只在内存里
     */
    private final File file;
    /**
     * 上次持久化之后是否有变更
     */
    private volatile boolean dirty;

    public AiSimpleVectorIndex(File file) {
        this.file = file;
        if (file == null) {
            return;
        }
        // 1. 启动加载
        load();
        // 2. 定时持久化；关闭时再持久化一次
        Timer timer = new Timer("AiSimpleVectorIndexTimer-" + file.getName(), true);
        timer.scheduleAtFixedRate(new TimerTask() {

            @Override
            public void run() {
                save();
            }

        }, SAVE_INTERVAL.toMillis(), SAVE_INTERVAL.toMillis());
        RuntimeUtil.addShutdownHook(this::save);
    }

    /**
     * 写入索引项：编号已存在时覆盖
     */
    public void put(Collection<Entry> items) {
        items.forEach(item -> entries.put(item.getId(), item));
        dirty = true;
    }

    /**
     * 按编号删除；不存在的编号忽略
     */
    public void remove(Collection<String> ids) {
        ids.forEach(entries::remove);
        dirty = true;
    }

    public int size() {
        return entries.size();
    }

    /**
     * 相似度检索
     *
     * @param query     查询向量
     * @param topK      返回的最大条数
     * @param threshold 余弦相似度的阈值，小于阈值的不返回
     * @param filter    元数据的等值过滤条件，可空
     * @return 命中项，按余弦相似度降序
     */
    public List<Hit> search(float[] query, int topK, double threshold, Map<String, Object> filter) {
        List<Hit> hits = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (!matches(entry, filter) || entry.getVector() == null || entry.getVector().length != query.length) {
                continue; // 维度不同（换过向量模型的旧数据）无法比较
            }
            double score = cosineSimilarity(query, entry.getVector());
            if (score >= threshold) {
                hits.add(new Hit(entry, score));
            }
        }
        hits.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return hits.size() > topK ? new ArrayList<>(hits.subList(0, Math.max(topK, 0))) : hits;
    }

    /**
     * 判断索引项是否满足元数据过滤条件：各条件按字符串相等比较，没有条件时都满足
     */
    private static boolean matches(Entry entry, Map<String, Object> filter) {
        if (MapUtil.isEmpty(filter)) {
            return true;
        }
        for (Map.Entry<String, Object> condition : filter.entrySet()) {
            Object value = entry.getMetadata() != null ? entry.getMetadata().get(condition.getKey()) : null;
            if (ObjUtil.notEqual(StrUtil.toStringOrNull(value), StrUtil.toStringOrNull(condition.getValue()))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 计算两个向量的余弦相似度；任一向量为零向量时返回 0
     */
    private static double cosineSimilarity(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return normA == 0 || normB == 0 ? 0 : dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    // ========== 持久化 ==========

    /**
     * 从文件加载索引项；文件不存在或为空时只创建上级目录
     */
    private void load() {
        if (!file.exists() || file.length() == 0) {
            FileUtil.mkParentDirs(file);
            return;
        }
        List<Entry> items = JsonUtils.parseArray(FileUtil.readString(file, StandardCharsets.UTF_8), Entry.class);
        if (items != null) {
            items.forEach(item -> entries.put(item.getId(), item));
        }
        log.info("[load][向量索引({}) 加载 {} 条]", file.getAbsolutePath(), entries.size());
    }

    /**
     * 持久化：先写临时文件再替换，避免写到一半时进程退出导致文件损坏
     */
    public synchronized void save() {
        if (file == null || !dirty) {
            return;
        }
        dirty = false;
        try {
            File temp = new File(file.getAbsolutePath() + ".tmp");
            FileUtil.writeString(JsonUtils.toJsonString(new ArrayList<>(entries.values())), temp, StandardCharsets.UTF_8);
            FileUtil.move(temp, file, true);
        } catch (RuntimeException ex) {
            dirty = true;
            log.error("[save][向量索引({}) 持久化失败]", file.getAbsolutePath(), ex);
        }
    }

    /**
     * 索引项
     */
    @Data
    public static class Entry {

        /**
         * 文档编号
         */
        private String id;
        /**
         * 文本
         */
        private String text;
        /**
         * 元数据
         */
        private Map<String, Object> metadata;
        /**
         * 向量
         */
        private float[] vector;

    }

    /**
     * 命中项
     */
    @Data
    @AllArgsConstructor
    public static class Hit {

        private Entry entry;
        /**
         * 余弦相似度，-1 ~ 1
         */
        private double score;

    }

}
