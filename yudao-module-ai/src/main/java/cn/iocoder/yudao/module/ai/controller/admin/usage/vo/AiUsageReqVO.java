package cn.iocoder.yudao.module.ai.controller.admin.usage.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.Accessors;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

/**
 * 管理后台 - AI 用量分析 Request VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 用量分析 Request VO，汇总、趋势、明细共用同一组筛选条件")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Accessors(chain = true)
public class AiUsageReqVO extends PageParam {

    public static final String GRANULARITY_DAY = "day";
    public static final String GRANULARITY_HOUR = "hour";

    public static final String DIMENSION_USER = "user";
    public static final String DIMENSION_AGENT = "agent";
    public static final String DIMENSION_MODEL = "model";
    public static final String DIMENSION_DATE = "date";

    @Schema(description = "时间范围：会话侧按消息创建时间，请求侧按请求开始时间", example = "[2026-11-15 00:00:00, 2026-11-21 23:59:59]")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] beginTime;

    @Schema(description = "Agent 编号", example = "1")
    private Long agentId;

    @Schema(description = "模型编号，按实际使用的模型", example = "2048")
    private Long modelId;

    @Schema(description = "用户编号", example = "1024")
    private Long userId;

    @Schema(description = "趋势粒度：day 按日（默认）、hour 按小时（时间范围不超过 2 天）", example = "day")
    private String granularity;

    @Schema(description = "明细维度：user 用户（默认）、agent、model、date", example = "user")
    private String dimension;

}
