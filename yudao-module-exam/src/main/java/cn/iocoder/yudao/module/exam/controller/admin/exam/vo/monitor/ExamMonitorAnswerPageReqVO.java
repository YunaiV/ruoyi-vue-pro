package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 在考监控答卷分页 Request VO")
@Data
public class ExamMonitorAnswerPageReqVO extends PageParam {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "姓名", example = "芋道")
    private String nickname;

    @Schema(description = "答卷状态，参见 ExamAnswerStatusEnum 枚举", example = "1")
    @InEnum(ExamAnswerStatusEnum.class)
    private Integer status;

    @Schema(description = "是否在线；只对答题中的答卷有效", example = "true")
    private Boolean online;

}
