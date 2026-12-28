package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 试卷更新状态 Request VO")
@Data
public class ExamPaperUpdateStatusReqVO {

    @Schema(description = "试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试卷编号不能为空")
    private Long id;

    @Schema(description = "状态，参见 ExamPaperStatusEnum 枚举；只支持已发布与已停用之间的切换",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "状态不能为空")
    @InEnum(value = ExamPaperStatusEnum.class, message = "修改状态必须是 {value}")
    private Integer status;

}
