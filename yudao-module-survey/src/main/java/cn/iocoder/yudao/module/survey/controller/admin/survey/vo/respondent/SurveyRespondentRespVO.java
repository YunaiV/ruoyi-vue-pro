package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷填报对象 Response VO")
@Data
public class SurveyRespondentRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对象类型，参见 SurveyRespondentTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "来源，参见 SurveyRespondentSourceEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer source;

    @Schema(description = "员工用户编号", example = "1")
    private Long userId;

    @Schema(description = "员工昵称", example = "芋道")
    private String nickname;

    @Schema(description = "员工部门", example = "研发部")
    private String deptName;

    @Schema(description = "外部凭证，已打码", example = "13****00")
    private String extKeyMask;

    @Schema(description = "外部人员姓名", example = "张三")
    private String extName;

    @Schema(description = "外部人员邮箱", example = "test@example.com")
    private String extEmail;

    @Schema(description = "填写状态，参见 SurveyRespondentFillStatusEnum 枚举；匿名问卷不返回", example = "1")
    private Integer fillStatus;

    @Schema(description = "已提交次数，匿名问卷不返回", example = "1")
    private Integer submitCount;

    @Schema(description = "首次访问表单时间，匿名问卷不返回")
    private LocalDateTime visitedTime;

    @Schema(description = "最后提交时间，匿名问卷不返回")
    private LocalDateTime lastSubmitTime;

}
