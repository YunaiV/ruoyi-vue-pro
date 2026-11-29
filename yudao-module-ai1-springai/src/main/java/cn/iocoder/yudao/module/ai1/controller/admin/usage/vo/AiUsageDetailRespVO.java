package cn.iocoder.yudao.module.ai1.controller.admin.usage.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 管理后台 - AI 用量明细 Response VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 用量明细 Response VO，按用户、Agent、模型或日期分组")
@Data
@Accessors(chain = true)
public class AiUsageDetailRespVO {

    @Schema(description = "用户编号，按用户分组时有值", example = "1024")
    private Long userId;

    @Schema(description = "用户昵称", example = "芋艿")
    private String userNickname;

    @Schema(description = "Agent 编号，按 Agent 分组时有值", example = "1")
    private Long agentId;

    @Schema(description = "Agent 名称", example = "通用助手")
    private String agentName;

    @Schema(description = "模型编号，按模型分组时有值", example = "2048")
    private Long modelId;

    @Schema(description = "模型名称", example = "通义千问 Plus")
    private String modelName;

    @Schema(description = "日期，按日期分组时有值", example = "2026-11-21")
    private String date;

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

    @Schema(description = "成功请求的平均耗时，单位：毫秒", example = "1500")
    private Long avgDuration;

    @Schema(description = "缓存命中率，单位：百分比（0 ~ 100），口径同用量汇总；该分组没有覆盖请求时为空", example = "35.20")
    private BigDecimal cacheHitRate;

    @Schema(description = "缓存覆盖的请求数，口径同用量汇总", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Long cacheCoveredRequestCount = 0L;

    @Schema(description = "缓存覆盖的基数：用量已知的请求数", requiredMode = Schema.RequiredMode.REQUIRED, example = "98")
    private Long cacheEligibleRequestCount = 0L;

    @Schema(description = "覆盖请求的缓存读取 Token 合计；没有覆盖请求时为空", example = "3520")
    private Long cacheReadInputTokens;

    @Schema(description = "覆盖请求的完整输入 Token 合计；没有覆盖请求时为空", example = "10000")
    private Long cacheCoveredInputTokens;

    @Schema(description = "最近使用时间：会话侧最近消息与请求侧最近请求中较晚者")
    private LocalDateTime lastUsedTime;

}
