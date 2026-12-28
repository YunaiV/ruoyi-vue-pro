package cn.iocoder.yudao.module.survey.controller.admin.open.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 公开查询结果 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyPublicQueryResultRespVO {

    @Schema(description = "线上版本的问卷内容，只含可见题目；没有匹配的答卷时题目为空", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

    @Schema(description = "匹配的答卷", requiredMode = Schema.RequiredMode.REQUIRED)
    @ToString.Exclude
    private List<Answer> answerList;

    @Schema(description = "答卷")
    @Data
    public static class Answer {

        @Schema(description = "答卷编号，修改时传回", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long answerId;

        @Schema(description = "答案，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
        private Map<String, Object> answers;

        @Schema(description = "提交时间")
        private LocalDateTime endTime;

        @Schema(description = "答卷所属版本的问卷内容，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED)
        private SurveySchema schema;

        @Schema(description = "可见题目的字段权限，键为题目 Key，值参见 SurveyPublicQueryFieldPermissionEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":2}")
        private Map<String, Integer> fields;

        @Schema(description = "可修改题目的名额余量", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<SurveyPublicQuotaRespVO> quotas;

    }

}
