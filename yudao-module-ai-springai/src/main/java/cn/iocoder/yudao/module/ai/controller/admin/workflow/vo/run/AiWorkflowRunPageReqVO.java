package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowRunStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 工作流运行分页 Request VO")
@Data
public class AiWorkflowRunPageReqVO extends PageParam {

    @Schema(description = "工作流编号", example = "12")
    private Long workflowId;

    @Schema(description = "状态，参见 AiWorkflowRunStatusEnum 枚举", example = "20")
    @InEnum(AiWorkflowRunStatusEnum.class)
    private Integer status;

    @Schema(description = "是否草稿调试：true 只查草稿调试，false 只查正式运行", example = "false")
    private Boolean debug;

    @Schema(description = "版本号：只查该版本的正式运行", example = "3")
    private Integer version;

    @Schema(description = "触发用户编号", hidden = true)
    private Long userId;

    @Schema(description = "开始时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "开始时间范围格式不正确")
    private LocalDateTime[] startTime;

}
