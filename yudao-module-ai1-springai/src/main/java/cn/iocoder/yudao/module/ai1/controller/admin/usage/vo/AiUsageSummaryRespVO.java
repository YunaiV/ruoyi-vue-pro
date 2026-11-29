package cn.iocoder.yudao.module.ai1.controller.admin.usage.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 管理后台 - AI 用量汇总 Response VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 用量汇总 Response VO")
@Data
@Accessors(chain = true)
public class AiUsageSummaryRespVO {

    // ========== 活跃用户、Agent、会话数：请求日志中产生模型请求的去重 user_id、agent_id、session_id，只取对话业务类型 ==========

    @Schema(description = "活跃用户数：产生模型请求的去重用户", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long activeUserCount;

    @Schema(description = "活跃 Agent 数：产生模型请求的去重 Agent，不含没有 Agent 的请求", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long activeAgentCount;

    @Schema(description = "会话数：产生模型请求的去重会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Long sessionCount;

    // ========== 消息数：关联会话与消息，排除已删除会话；与模型多轮请求不等价 ==========

    @Schema(description = "消息数：用户与助手消息合计", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long messageCount;

    // ========== 请求侧：直接查请求日志，只取对话业务类型 ==========

    @Schema(description = "请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long requestCount;

    @Schema(description = "成功数", requiredMode = Schema.RequiredMode.REQUIRED, example = "95")
    private Long successCount;

    @Schema(description = "失败数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long failCount;

    @Schema(description = "取消数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long cancelCount;

    @Schema(description = "已知输入 Token 合计", example = "12000")
    private Long inputTokens;

    @Schema(description = "已知输出 Token 合计", example = "8000")
    private Long outputTokens;

    @Schema(description = "已知合计 Token，只累加用量已知的记录", example = "20000")
    private Long totalTokens;

    @Schema(description = "用量已知的请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "98")
    private Long knownUsageCount;

    @Schema(description = "用量未知的请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long unknownUsageCount;

    @Schema(description = "成功请求的平均耗时，单位：毫秒", example = "1500")
    private Long avgDuration;

    // ========== 缓存命中：只在「缓存读取已知」的请求上计算，见 cacheCoveredRequestCount ==========

    @Schema(description = "缓存命中率，单位：百分比（0 ~ 100，保留 2 位小数）；= 覆盖请求的缓存读取 Token ÷ 覆盖请求的完整输入 Token；"
            + "没有覆盖请求或覆盖请求的输入合计为 0 时为空", example = "35.20")
    private BigDecimal cacheHitRate;

    @Schema(description = "缓存覆盖的请求数：用量已知、且明确返回缓存读取的请求，是 cacheEligibleRequestCount 的子集",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Long cacheCoveredRequestCount;

    @Schema(description = "缓存覆盖的基数：用量已知（输入、输出都已知）的请求数，同 knownUsageCount",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "98")
    private Long cacheEligibleRequestCount;

    @Schema(description = "覆盖请求的缓存读取 Token 合计，不含缓存写入；没有覆盖请求时为空", example = "3520")
    private Long cacheReadInputTokens;

    @Schema(description = "覆盖请求的完整输入 Token 合计，即命中率的分母；没有覆盖请求时为空", example = "10000")
    private Long cacheCoveredInputTokens;

}
