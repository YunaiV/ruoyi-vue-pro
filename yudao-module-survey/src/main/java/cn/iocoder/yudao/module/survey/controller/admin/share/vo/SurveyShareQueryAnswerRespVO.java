package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "匿名访问 - 公开查询答卷 Response VO")
@Data
public class SurveyShareQueryAnswerRespVO {

    @Schema(description = "答卷编号，查询详情与修改时传回", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerId;

    @Schema(description = "答案，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    private Map<String, Object> answers;

    @Schema(description = "提交时间")
    private LocalDateTime endTime;

    @Schema(description = "答卷所属版本的问卷内容，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

}
