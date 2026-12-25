package cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 请求日志分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AiRequestLogPageReqVO extends PageParam {

    @Schema(description = "请求编号（本地 UUID）", example = "0b4f6c0e-7d3c-4f0e-9a3c-1f2a3b4c5d6e")
    private String requestId;

    @Schema(description = "用户编号", example = "1024")
    private Long userId;

    @Schema(description = "业务类型，参见 AiRequestLogBizTypeEnum 枚举", example = "1")
    @InEnum(value = AiRequestLogBizTypeEnum.class, message = "业务类型必须是 {value}")
    private Integer bizType;

    @Schema(description = "Agent 编号", example = "1")
    private Long agentId;

    @Schema(description = "会话编号", example = "1024")
    private Long sessionId;

    @Schema(description = "平台，参见 AiPlatformEnum 枚举", example = "ALIBABA")
    @InEnum(value = AiPlatformEnum.class, message = "平台必须是 {value}")
    private String platform;

    @Schema(description = "模型编号", example = "2048")
    private Long modelId;

    @Schema(description = "模型标识，模糊匹配", example = "qwen-plus")
    private String model;

    @Schema(description = "状态，参见 AiRequestLogStatusEnum 枚举", example = "20")
    @InEnum(value = AiRequestLogStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "开始时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "开始时间范围格式不正确")
    private LocalDateTime[] beginTime;

}
