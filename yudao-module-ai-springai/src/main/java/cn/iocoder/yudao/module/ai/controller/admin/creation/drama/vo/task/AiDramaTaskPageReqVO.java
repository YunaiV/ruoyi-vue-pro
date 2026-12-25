package cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.task;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.creation.drama.AiDramaStatusEnum;
import cn.iocoder.yudao.module.ai.enums.creation.drama.AiDramaTaskTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 短剧生成任务分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiDramaTaskPageReqVO extends PageParam {

    @Schema(description = "任务类型，参见 AiDramaTaskTypeEnum 枚举", example = "4")
    @InEnum(AiDramaTaskTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 AiDramaStatusEnum 枚举", example = "50")
    @InEnum(AiDramaStatusEnum.class)
    private Integer status;

    @Schema(description = "用户编号", example = "1")
    private Long userId;

    @Schema(description = "项目编号", example = "1")
    private Long projectId;

    @Schema(description = "模型编号", example = "1")
    private Long modelId;

    @Schema(description = "更新时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "更新时间范围格式不正确")
    private LocalDateTime[] updateTime;

}
