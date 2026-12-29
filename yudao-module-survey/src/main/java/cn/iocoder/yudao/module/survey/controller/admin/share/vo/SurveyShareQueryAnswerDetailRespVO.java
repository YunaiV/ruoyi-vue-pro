package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyQuotaRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "匿名访问 - 公开查询答卷详情 Response VO")
@Data
public class SurveyShareQueryAnswerDetailRespVO extends SurveyShareQueryAnswerRespVO {

    @Schema(description = "可见题目的字段权限，键为题目 Key，值参见 SurveyPublicQueryFieldPermissionEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":2}")
    private Map<String, Integer> fields;

    @Schema(description = "可修改题目的名额余量", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuotaRespVO> quotas;

}
