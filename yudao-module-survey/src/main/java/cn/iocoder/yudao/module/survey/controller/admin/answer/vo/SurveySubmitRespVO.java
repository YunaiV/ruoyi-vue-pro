package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 答卷提交结果 Response VO")
@Data
public class SurveySubmitRespVO {

    @Schema(description = "提交结果，参见 SurveySubmitOutcomeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer outcome;

    @Schema(description = "结果页类型，参见 SurveyResultTypeEnum 枚举；重复提交时为空", example = "0")
    private Integer resultType;

    @Schema(description = "自定义的提示文案，可能为富文本；没有设置、甄别淘汰或重复提交时为空，由前端展示默认文案", example = "提交成功，感谢您的参与")
    private String message;

    @Schema(description = "结果页配图地址，提交成功且已设置配图时返回", example = "https://www.iocoder.cn/thanks.png")
    private String resultImageUrl;

    @Schema(description = "跳转地址，结果页类型为跳转链接时返回", example = "https://www.iocoder.cn")
    private String redirectUrl;

    @Schema(description = "投票结果，结果页类型为投票结果时返回")
    private List<SurveyQuestionStatRespVO> votes;

    @Schema(description = "测评结果，结果页类型为测评结果时返回")
    private SurveyScoreResult evaluation;

    @Schema(description = "本次提交生成、且在结果页展示的随机编号；没有时为空")
    private List<GeneratedCode> generatedCodes;

    @Schema(description = "签到核销码；没有开启签到核销，或重复提交时为空", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "随机编号")
    @Data
    public static class GeneratedCode {

        @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_code")
        private String questionKey;

        @Schema(description = "题目标题，纯文本", requiredMode = Schema.RequiredMode.REQUIRED, example = "报名编号")
        private String title;

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "BM-20261231-482910")
        private String code;

    }

}
