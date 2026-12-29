package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 作业详情 Response VO")
@Data
public class LmsTeachingHomeworkDetailRespVO {

    @Schema(description = "作业", requiredMode = Schema.RequiredMode.REQUIRED)
    private LmsHomeworkRespVO homework;

    @Schema(description = "全部提交轮次，按轮次倒序", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LmsHomeworkRespVO> histories;

    @Schema(description = "是否提交即完课", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean completeOnSubmit;

}
