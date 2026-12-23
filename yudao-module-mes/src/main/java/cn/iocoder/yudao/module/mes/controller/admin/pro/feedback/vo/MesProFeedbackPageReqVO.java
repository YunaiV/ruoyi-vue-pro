package cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 生产报工分页 Request VO")
@Data
public class MesProFeedbackPageReqVO extends PageParam {

    @Schema(description = "报工单编号", example = "FB202503")
    private String code;

    @Schema(description = "报工类型，参见 MesProFeedbackTypeEnum 枚举", example = "1")
    @InEnum(MesProFeedbackTypeEnum.class)
    private Integer type;

    @Schema(description = "生产工单编号", example = "1")
    private Long workOrderId;

    @Schema(description = "状态，参见 MesProFeedbackStatusEnum 枚举", example = "0")
    @InEnum(MesProFeedbackStatusEnum.class)
    private Integer status;

    @Schema(description = "报工时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "报工时间范围格式不正确")
    private LocalDateTime[] feedbackTime;

    @Schema(description = "产品物料编号", example = "100")
    private Long itemId;

    @Schema(description = "报工人编号", example = "1")
    private Long feedbackUserId;

    @Schema(description = "记录人编号（创建人）", example = "1")
    private String creator;

}
