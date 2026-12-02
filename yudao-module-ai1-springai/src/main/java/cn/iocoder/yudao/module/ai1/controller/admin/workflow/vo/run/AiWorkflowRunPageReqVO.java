package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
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

    @Schema(description = "开始时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] startTime;

}
