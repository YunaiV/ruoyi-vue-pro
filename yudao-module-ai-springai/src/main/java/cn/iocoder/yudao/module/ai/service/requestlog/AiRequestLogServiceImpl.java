package cn.iocoder.yudao.module.ai.service.requestlog;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogStatisticsRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.dal.mysql.requestlog.AiRequestLogMapper;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.util.AiSanitizerUtils;
import cn.iocoder.yudao.module.ai.util.AiUsageUtils;
import cn.iocoder.yudao.module.ai.util.AiUsageUtils.UsageSnapshot;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * AI 请求日志 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiRequestLogServiceImpl implements AiRequestLogService {

    @Resource
    private AiRequestLogMapper requestLogMapper;

    // ========== 采集：创建快照、按响应记录用量与元数据 ==========

    @Override
    public AiRequestLogCreateReqDTO buildCreateReqDTO(String requestId, Long userId, AiRequestLogBizTypeEnum bizType, Long bizId, AiModelDO model) {
        return new AiRequestLogCreateReqDTO().setRequestId(requestId).setUserId(userId)
                .setTenantId(TenantContextHolder.getTenantId())
                .setBizType(bizType.getType()).setBizId(bizId)
                .setPlatform(model.getPlatform()).setModelId(model.getId()).setModel(model.getModel())
                .setBeginTime(LocalDateTime.now()).setResponseMetadata(new LinkedHashMap<>());
    }

    @Override
    public void setCreateReqDTO(AiRequestLogCreateReqDTO createReqDTO, ChatResponse response, String roundKey) {
        if (response == null && roundKey == null) {
            return;
        }
        // 流式 chunk（ChatClient 工具调用时在 Reactor 线程回调）与取消、收尾可能并发，按单个请求加锁，同时保证跨线程可见
        synchronized (createReqDTO) {
            // 已创建请求日志（endTime 已设置），不再设置
            if (createReqDTO.getEndTime() != null) {
                return;
            }
            try {
                // 1.1 轮次：按轮次采集时直接使用轮次键（轮次开始即登记）；否则按响应编号区分，带编号的 chunk（无论有没有 usage）都更新，
                // 没有编号的后续 chunk 沿用（部分厂商只有首个 chunk 带编号）。出现过的轮次用于判断缓存读取是否覆盖了每一轮
                String responseId = response != null && response.getMetadata() != null ? response.getMetadata().getId() : null;
                if (roundKey != null) {
                    createReqDTO.getRoundKeys().add(roundKey);
                } else if (StrUtil.isNotBlank(responseId)) {
                    createReqDTO.setLastResponseId(responseId);
                    createReqDTO.getRoundKeys().add(responseId);
                }
                if (response == null) {
                    createReqDTO.setCacheReadInputTokens(sumCacheReadTokens(createReqDTO));
                    return;
                }
                // 1.2 用量：有效 usage 作为「该轮模型调用」的快照（同一轮的流式 chunk 覆盖同一项，只保留最新一份），
                // 多轮模型调用（如工具调用后继续生成）的输入、输出 Token 累加；合计 Token 由 createReqDTO 按输入、输出计算。
                // 输入、输出、缓存读取都未知的快照（全 null / 空原生用量）不覆盖同一轮已有的快照
                Usage usage = response.getMetadata() != null ? response.getMetadata().getUsage() : null;
                boolean usagePresent = AiUsageUtils.isUsagePresent(usage);
                boolean usageKnown = false;
                if (usagePresent) {
                    String snapshotKey = roundKey != null ? roundKey : StrUtil.nullToEmpty(createReqDTO.getLastResponseId());
                    UsageSnapshot snapshot = AiUsageUtils.extractUsage(response, createReqDTO.getPlatform());
                    usageKnown = !isUnknown(snapshot);
                    if (usageKnown || !createReqDTO.getUsageSnapshots().containsKey(snapshotKey)) {
                        createReqDTO.getUsageSnapshots().put(snapshotKey, snapshot);
                    }
                    createReqDTO.setInputTokens(sumTokens(createReqDTO.getUsageSnapshots().values(), UsageSnapshot::getInputTokens))
                            .setOutputTokens(sumTokens(createReqDTO.getUsageSnapshots().values(), UsageSnapshot::getOutputTokens));
                }
                // 1.3 缓存读取：每个 chunk 都重新判定。新一轮模型调用已出现、但还没有用量时为 null，不把之前各轮的缓存读取当作整次结果
                createReqDTO.setCacheReadInputTokens(sumCacheReadTokens(createReqDTO));

                // 2. 元数据
                // 2.1 转换本次响应的元数据快照
                Map<String, Object> metadata = AiUsageUtils.extractResponseMetadata(response);
                if (metadata == null) {
                    return;
                }
                Map<String, Object> target = createReqDTO.getResponseMetadata();
                if (target == null) {
                    target = new LinkedHashMap<>();
                    createReqDTO.setResponseMetadata(target);
                }
                // 2.2 usage：与用量快照同一判定，已知 usage（含明确 0）整体替换；无效 usage（null、EmptyUsage 等）不覆盖，
                // 全未知 usage（全 null / 空原生用量）只在还没有 usage 时记录，不抹掉之前的有效 usage
                Object usageNode = metadata.remove(AiUsageUtils.USAGE_KEY);
                if (usageKnown || (usagePresent && !target.containsKey(AiUsageUtils.USAGE_KEY))) {
                    target.put(AiUsageUtils.USAGE_KEY, usageNode);
                }
                // 2.3 generations：按 index 合并到同一项
                mergeGenerations(target, metadata.remove(AiUsageUtils.GENERATIONS_KEY));
                // 2.4 快照失败记录：去重追加
                mergeSnapshotErrors(target, metadata.remove(AiUsageUtils.SNAPSHOT_ERRORS_KEY));
                // 2.5 其余字段：按非空值合并
                mergeMap(target, metadata);
            } catch (Exception ex) {
                log.warn("[setCreateReqDTO][requestId({}) 记录响应元数据失败]", createReqDTO.getRequestId(), ex);
            }
        }
    }

    // ========== 落库 ==========

    @Override
    @Async
    public void createRequestLogAsync(AiRequestLogCreateReqDTO createReqDTO) {
        // 结束时间在后台开始写入时记录，耗时可能包含线程池排队时间
        try {
            getSelf().createRequestLog(createReqDTO);
        } catch (Exception ex) {
            log.error("[createRequestLogAsync][requestId({}) 记录请求日志失败]", createReqDTO.getRequestId(), ex);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void createRequestLog(AiRequestLogCreateReqDTO createReqDTO) {
        // 1. 设置结束时间，并生成日志：耗时、合计 Token 在保存时计算
        AiRequestLogDO requestLog;
        synchronized (createReqDTO) {
            if (createReqDTO.getEndTime() != null) {
                return;
            }
            LocalDateTime endTime = LocalDateTime.now();
            createReqDTO.setEndTime(endTime);
            requestLog = BeanUtils.toBean(createReqDTO, AiRequestLogDO.class, o -> o
                    .setDuration(Duration.between(createReqDTO.getBeginTime(), endTime).toMillis())
                    .setTotalTokens(createReqDTO.getTotalTokens()) // 只有 getter，BeanUtils 不会复制，需要手动设置
                    .setResponseMetadata(MapUtil.isEmpty(createReqDTO.getResponseMetadata()) ? null
                            : createReqDTO.getResponseMetadata()));
            // 1.2 缓存读取只在用量完整（合计 Token 已知）且落在 [0, 完整输入] 内时落库，否则为 null，不按 0 处理
            Long cacheReadTokens = requestLog.getCacheReadInputTokens();
            if (cacheReadTokens != null && (requestLog.getTotalTokens() == null
                    || cacheReadTokens < 0 || cacheReadTokens > requestLog.getInputTokens())) {
                requestLog.setCacheReadInputTokens(null);
            }
            // 1.3 落库前统一脱敏：apiKey、Authorization、Bearer token、MCP headers / env 等秘密值不得明文落库
            requestLog.setErrorMessage(AiSanitizerUtils.sanitizeText(requestLog.getErrorMessage()))
                    .setResponseMetadata(AiSanitizerUtils.sanitizeMetadata(requestLog.getResponseMetadata()));
        }
        // 2.1 异步结束时没有登录上下文，使用请求开始时捕获的用户作为创建者、更新者
        String operator = StrUtil.toStringOrNull(createReqDTO.getUserId());
        requestLog.setCreator(operator).setUpdater(operator);
        // 2.2 按请求开始时捕获的租户插入
        TenantUtils.execute(createReqDTO.getTenantId(), () -> requestLogMapper.insert(requestLog));
    }

    // ========== 查询 ==========

    @Override
    public AiRequestLogDO getRequestLog(Long id) {
        return requestLogMapper.selectById(id);
    }

    @Override
    public PageResult<AiRequestLogDO> getRequestLogPage(AiRequestLogPageReqVO pageReqVO) {
        return requestLogMapper.selectPage(pageReqVO);
    }

    @Override
    public AiRequestLogStatisticsRespVO getRequestLogStatistics(AiRequestLogPageReqVO pageReqVO) {
        return requestLogMapper.selectStatistics(pageReqVO);
    }

    // ========== 辅助：用量累加 ==========

    /**
     * 累加各次模型调用的 Token：全部未知时为 null；存在已知值时，未知的调用按 0 计
     */
    // TODO @AI：CollectionUtils sum；
    private static Long sumTokens(Collection<UsageSnapshot> snapshots, Function<UsageSnapshot, Long> getter) {
        Long sum = null;
        for (UsageSnapshot snapshot : snapshots) {
            Long value = getter.apply(snapshot);
            if (value != null) {
                sum = (sum == null ? 0L : sum) + value;
            }
        }
        return sum;
    }

    /**
     * 是否为完全未知的用量快照：输入、输出、缓存读取都为 null
     */
    private static boolean isUnknown(UsageSnapshot snapshot) {
        return snapshot.getInputTokens() == null && snapshot.getOutputTokens() == null
                && snapshot.getCacheReadInputTokens() == null;
    }

    /**
     * 累加各次模型调用的缓存读取 Token
     *
     * 与输入、输出「已知部分按 0 补齐」不同，缓存读取只在整次请求完整时才返回，保证它是落库输入 Token 的子集：
     * 1. 整次请求的输入、输出都已知
     * 2. 出现过的每一轮模型调用都有用量快照：新一轮模型调用已开始、但最终没有用量时，不把之前各轮的缓存读取当作整次结果
     * 3. 每一轮的输入、输出、缓存读取都已知（同一轮最终快照配齐），且缓存读取落在 [0, 该轮完整输入] 内
     *
     * @param createReqDTO 请求日志的创建快照
     * @return 缓存读取 Token 合计；不满足以上条件时为 null，厂商明确返回 0 时为 0
     */
    private static Long sumCacheReadTokens(AiRequestLogCreateReqDTO createReqDTO) {
        // 1. 整次请求覆盖检查：输入、输出都已知，且出现过的每一轮都有用量快照
        Map<String, UsageSnapshot> snapshots = createReqDTO.getUsageSnapshots();
        if (createReqDTO.getInputTokens() == null || createReqDTO.getOutputTokens() == null || snapshots.isEmpty()
                || !snapshots.keySet().containsAll(createReqDTO.getRoundKeys())) {
            return null;
        }
        long sum = 0L;
        for (UsageSnapshot snapshot : snapshots.values()) {
            // 2. 逐轮校验：任一轮输入、输出、缓存读取未知，或缓存读取超出 [0, 该轮完整输入]，整次结果为 null
            Long inputTokens = snapshot.getInputTokens();
            Long cacheReadTokens = snapshot.getCacheReadInputTokens();
            if (inputTokens == null || snapshot.getOutputTokens() == null || cacheReadTokens == null
                    || cacheReadTokens < 0 || cacheReadTokens > inputTokens) {
                return null;
            }
            // 3. 累加：明确返回的 0 照常计入
            sum += cacheReadTokens;
        }
        return sum;
    }

    // ========== 辅助：元数据合并 ==========

    /**
     * 合并 generations 元数据
     *
     * 流式每个 chunk 都会带上 generation，按 index 合并到同一项，避免重复追加
     *
     * @param target 合并目标
     * @param value  本次响应的 generations 元数据
     */
    @SuppressWarnings("unchecked")
    private static void mergeGenerations(Map<String, Object> target, Object value) {
        if (!(value instanceof List)) {
            return;
        }
        List<Map<String, Object>> targetGenerations = (List<Map<String, Object>>) target
                .computeIfAbsent(AiUsageUtils.GENERATIONS_KEY, key -> new ArrayList<>());
        for (Object item : (List<Object>) value) {
            if (!(item instanceof Map)) {
                continue;
            }
            // 1. 按 index 查找已有项，不存在则新增
            Map<String, Object> generation = (Map<String, Object>) item;
            Object index = generation.get(AiUsageUtils.GENERATION_INDEX_KEY);
            Map<String, Object> existing = CollUtil.findOne(targetGenerations,
                    targetGeneration -> Objects.equals(targetGeneration.get(AiUsageUtils.GENERATION_INDEX_KEY), index));
            if (existing == null) {
                existing = new LinkedHashMap<>();
                targetGenerations.add(existing);
            }
            // 2. 合并非空值
            mergeMap(existing, generation);
        }
    }

    /**
     * 合并元数据快照的错误信息
     *
     * @param target 合并目标
     * @param value  本次响应的错误信息列表
     */
    @SuppressWarnings("unchecked")
    private static void mergeSnapshotErrors(Map<String, Object> target, Object value) {
        if (!(value instanceof List) || ((List<Object>) value).isEmpty()) {
            return;
        }
        List<Object> targetErrors = (List<Object>) target.computeIfAbsent(AiUsageUtils.SNAPSHOT_ERRORS_KEY, key -> new ArrayList<>());
        // 流式每个 chunk 可能重复同一错误，去重保存
        for (Object error : (List<Object>) value) {
            if (!targetErrors.contains(error)) {
                targetErrors.add(error);
            }
        }
    }

    /**
     * 合并非空值，避免末尾 chunk 的空值覆盖已有字段
     *
     * @param target 合并目标
     * @param source 合并来源
     */
    @SuppressWarnings("unchecked")
    private static void mergeMap(Map<String, Object> target, Map<String, Object> source) {
        source.forEach((key, value) -> {
            // 1. 空值（null、空字符串、空集合、空 Map）跳过；数字 0、false 仍视为非空
            if (ObjUtil.isEmpty(value)) {
                return;
            }
            // 2. 嵌套 Map 递归合并，其余直接覆盖
            Object existing = target.get(key);
            if (existing instanceof Map && value instanceof Map) {
                mergeMap((Map<String, Object>) existing, (Map<String, Object>) value);
            } else {
                target.put(key, value instanceof Map ? new LinkedHashMap<>((Map<String, Object>) value) : value);
            }
        });
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private AiRequestLogServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
