package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.version;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷版本 Response VO")
@Data
public class SurveyVersionRespVO {

    @Schema(description = "版本编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long id;

    @Schema(description = "版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer version;

    @Schema(description = "发布时的标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    private String title;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "发布人昵称", example = "芋道")
    private String creatorName;

    @Schema(description = "发布时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "是否当前线上版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean current;

    @Schema(description = "发布时的简介，仅详情返回", example = "用时约 3 分钟")
    private String description;

    @Schema(description = "发布时的问卷内容，仅详情返回")
    private SurveySchema content;

}
