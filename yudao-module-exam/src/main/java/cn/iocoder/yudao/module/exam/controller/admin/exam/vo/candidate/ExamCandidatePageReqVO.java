package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 考试考生分页 Request VO")
@Data
public class ExamCandidatePageReqVO extends PageParam {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "姓名", example = "芋道")
    private String nickname;

    @Schema(description = "部门编号，包含下级部门", example = "100")
    private Long deptId;

    @Schema(description = "名单状态，参见 ExamCandidateStatusEnum 枚举", example = "0")
    @InEnum(ExamCandidateStatusEnum.class)
    private Integer status;

    @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举", example = "1")
    @InEnum(ExamPassStatusEnum.class)
    private Integer passStatus;

    @Schema(description = "是否已开考", example = "true")
    private Boolean attempted;

}
