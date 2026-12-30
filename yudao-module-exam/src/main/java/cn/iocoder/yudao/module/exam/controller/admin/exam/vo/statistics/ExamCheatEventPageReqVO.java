package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 作弊与违纪事件分页 Request VO")
@Data
public class ExamCheatEventPageReqVO extends PageParam {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "事件类型，参见 ExamEventTypeEnum 枚举；只支持切屏、监考警告、违纪作废", example = "1")
    @InEnum(ExamEventTypeEnum.class)
    private Integer eventType;

}
