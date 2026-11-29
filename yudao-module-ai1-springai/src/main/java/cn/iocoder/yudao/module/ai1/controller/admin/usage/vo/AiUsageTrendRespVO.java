package cn.iocoder.yudao.module.ai1.controller.admin.usage.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 管理后台 - AI 用量趋势 Response VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 用量趋势 Response VO，没有数据的日期或小时计数补 0，缓存命中率为空；时间点超过 1000 个时不补零")
@Data
@Accessors(chain = true)
public class AiUsageTrendRespVO {

    @Schema(description = "时间：按日为 yyyy-MM-dd，按小时为 yyyy-MM-dd HH:00", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11-21")
    private String time;

    @Schema(description = "活跃用户数：产生模型请求的去重用户", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long activeUserCount = 0L;

    @Schema(description = "会话数：产生模型请求的去重会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Long sessionCount = 0L;

    @Schema(description = "消息数：用户与助手消息合计", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long messageCount = 0L;

    @Schema(description = "请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long requestCount = 0L;

    @Schema(description = "失败数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long failCount = 0L;

    @Schema(description = "已知输入 Token 合计；有请求但用量全部未知时为空", example = "12000")
    private Long inputTokens = 0L;

    @Schema(description = "已知输出 Token 合计；有请求但用量全部未知时为空", example = "8000")
    private Long outputTokens = 0L;

    @Schema(description = "已知合计 Token；有请求但用量全部未知时为空", example = "20000")
    private Long totalTokens = 0L;

    @Schema(description = "缓存命中率，单位：百分比（0 ~ 100），口径同用量汇总；该时间点没有覆盖请求时为空", example = "35.20")
    private BigDecimal cacheHitRate;

    @Schema(description = "缓存覆盖的请求数，口径同用量汇总", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Long cacheCoveredRequestCount = 0L;

    @Schema(description = "缓存覆盖的基数：用量已知的请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "98")
    private Long cacheEligibleRequestCount = 0L;

    @Schema(description = "覆盖请求的缓存读取 Token 合计；没有覆盖请求时为空", example = "3520")
    private Long cacheReadInputTokens;

    @Schema(description = "覆盖请求的完整输入 Token 合计；没有覆盖请求时为空", example = "10000")
    private Long cacheCoveredInputTokens;

}
