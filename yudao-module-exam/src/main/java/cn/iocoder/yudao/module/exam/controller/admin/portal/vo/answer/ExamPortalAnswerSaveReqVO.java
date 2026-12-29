package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考场保存作答 Request VO")
@Data
public class ExamPortalAnswerSaveReqVO extends ExamPortalAnswerBaseReqVO {

    @Schema(description = "作答列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "作答列表不能为空")
    @Valid
    private List<ExamPortalAnswerItemReqVO> items;

}
