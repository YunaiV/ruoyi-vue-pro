package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyStyleConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "匿名访问 - 公开查询页 Response VO")
@Data
public class SurveyShareQueryRespVO {

    @Schema(description = "查询页名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "报名查询")
    private String name;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "活动报名")
    private String surveyTitle;

    @Schema(description = "是否需要查询密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean hasPassword;

    @Schema(description = "是否允许修改查询到的答卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean allowUpdate;

    @Schema(description = "查询条件", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Condition> conditions;

    @Schema(description = "外观")
    private SurveyStyleConfig style;

    @Schema(description = "查询条件")
    @Data
    public static class Condition {

        @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q1")
        private String questionKey;

        @Schema(description = "题目标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "姓名")
        private String title;

        @Schema(description = "题型", requiredMode = Schema.RequiredMode.REQUIRED, example = "input_text")
        private String type;

        @Schema(description = "日期题的填写粒度，参见 SurveyDateGranularityEnum 枚举类；其它题型为空", example = "month")
        private String granularity;

        @Schema(description = "选项")
        private List<SurveyOption> options;

    }

}
