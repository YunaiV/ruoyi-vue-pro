package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 考场播放听力音频 Request VO")
@Data
public class ExamPortalAnswerPlayAudioReqVO extends ExamPortalAnswerBaseReqVO {

    @Schema(description = "答卷试题编号，进入考场时返回", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷试题编号不能为空")
    private Long questionId;

}
