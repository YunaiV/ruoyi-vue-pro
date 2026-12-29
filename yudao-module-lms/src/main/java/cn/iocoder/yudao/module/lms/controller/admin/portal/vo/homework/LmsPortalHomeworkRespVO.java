package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework;

import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsHomeworkRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 学员作业 Response VO")
@Data
public class LmsPortalHomeworkRespVO {

    @Schema(description = "当前作业要求", example = "<p>作业要求</p>")
    private String question;

    @Schema(description = "是否允许提交", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean canSubmit;

    @Schema(description = "是否提交即完课", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean completeOnSubmit;

    @Schema(description = "最新一轮提交，为空表示未提交")
    private LmsHomeworkRespVO latest;

    @Schema(description = "全部提交轮次，按轮次倒序", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LmsHomeworkRespVO> histories;

}
