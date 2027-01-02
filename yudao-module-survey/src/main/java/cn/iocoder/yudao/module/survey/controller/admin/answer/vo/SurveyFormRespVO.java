package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 问卷填报表单 Response VO")
@Data
public class SurveyFormRespVO {

    @Schema(description = "问卷编号，仅内部填报返回", example = "1024")
    private Long surveyId;

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    private String code;

    @Schema(description = "版本号，提交时传回", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer version;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户满意度调查")
    private String title;

    @Schema(description = "问卷说明", example = "预计 3 分钟完成")
    private String description;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "问卷内容，不含计分规则", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

    @Schema(description = "抽中的题目 Key，只展示这些题目与说明、分页，提交时传回；没有开启卷内随机抽题时为空", example = "[\"q1\",\"q3\"]")
    private List<String> drawnQuestionKeys;

    @Schema(description = "名额余量", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuotaRespVO> quotas;

    @Schema(description = "服务端时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime serverTime;

    @Schema(description = "单文件上传上限，单位：MB", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer maxUploadMb;

    @Schema(description = "是否已配置 OCR 服务商；没有配置时，填写页不展示识图按钮", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean ocrEnabled;

    @Schema(description = "答题限时，单位：分钟；为空表示不限时", example = "30")
    private Integer answerTimeLimit;

    @Schema(description = "最短答题时长，单位：秒；为空表示不限", example = "60")
    private Integer minAnswerDuration;

    @Schema(description = "是否开启切屏监测", example = "false")
    private Boolean switchScreenMonitorEnabled;

    @Schema(description = "允许切屏的次数，达到后自动交卷；为空表示只记录与提醒", example = "3")
    private Integer maxSwitchScreenCount;

    @Schema(description = "是否开启提交前二次确认", example = "false")
    private Boolean submitConfirmEnabled;

    @Schema(description = "提交前确认提示语；没有开启，或使用默认提示语时为空", example = "确认提交答卷吗？")
    private String submitConfirmMessage;

    @Schema(description = "是否仅允许在微信内填写", example = "false")
    private Boolean wechatOnly;

    @Schema(description = "是否需要微信授权后填写", example = "false")
    private Boolean wechatAuthEnabled;

    @Schema(description = "微信分享标题，为空表示使用问卷标题", example = "邀您填写客户满意度调查")
    private String wechatShareTitle;

    @Schema(description = "微信分享描述，为空表示使用问卷说明", example = "只需 3 分钟")
    private String wechatShareDesc;

    @Schema(description = "微信分享图标地址，为空表示使用默认图标", example = "https://www.iocoder.cn/share.png")
    private String wechatShareImage;

    @Schema(description = "是否支持云端暂存；问卷已开启，且能识别当前填写人时支持", example = "true")
    private Boolean tempSaveEnabled;

    @Schema(description = "预填答案，来自云端暂存草稿或上次提交的答卷；没有时为空", example = "{\"q1\":\"张三\"}")
    private Map<String, Object> draftAnswers;

    @Schema(description = "预填答案的来源，参见 SurveyDraftSourceEnum 枚举；没有预填答案时为空", example = "draft")
    private String draftSource;

    @Schema(description = "云端暂存时已累计的作答用时，单位：秒；仅来源为云端暂存草稿时返回", example = "120")
    private Integer draftDuration;

    @Schema(description = "云端暂存时已累计的切屏次数；没有云端暂存草稿时为空", example = "2")
    private Integer draftSwitchScreenCount;

    @Schema(description = "服务端确认的已用时，从首次打开表单开始计算，单位：秒；没有设置答题限时与最短答题时长，或无法识别填写人时为空", example = "120")
    private Integer elapsedDuration;

    @Schema(description = "实时票数，Key 为题目 Key；匿名问卷，或没有题目开启作答页实时票数时为空")
    private Map<String, QuestionVoteStat> voteStats;

    @Schema(description = "一道选择题的实时票数")
    @Data
    public static class QuestionVoteStat {

        @Schema(description = "作答人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "25")
        private Integer total;

        @Schema(description = "各选项的票数，Key 为选项 Key，不含没有票的选项", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"o_1\":12}")
        private Map<String, Integer> counts;

    }

}
