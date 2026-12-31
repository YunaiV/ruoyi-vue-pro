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

    @Schema(description = "名额余量", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuotaRespVO> quotas;

    @Schema(description = "服务端时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime serverTime;

    @Schema(description = "单文件上传上限，单位：MB", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer maxUploadMb;

    @Schema(description = "答题限时，单位：分钟；为空表示不限时", example = "30")
    private Integer answerTimeLimit;

    @Schema(description = "最短答题时长，单位：秒；为空表示不限", example = "60")
    private Integer minAnswerDuration;

    @Schema(description = "是否开启提交前二次确认", example = "false")
    private Boolean submitConfirmEnabled;

    @Schema(description = "提交前确认提示语；没有开启，或使用默认提示语时为空", example = "确认提交答卷吗？")
    private String submitConfirmMessage;

    @Schema(description = "是否支持云端暂存；问卷已开启，且能识别当前填写人时支持", example = "true")
    private Boolean tempSaveEnabled;

    @Schema(description = "预填答案，来自云端暂存草稿或上次提交的答卷；没有时为空", example = "{\"q1\":\"张三\"}")
    private Map<String, Object> draftAnswers;

    @Schema(description = "预填答案的来源，参见 SurveyDraftSourceEnum 枚举；没有预填答案时为空", example = "draft")
    private String draftSource;

    @Schema(description = "云端暂存时已累计的作答用时，单位：秒；仅来源为云端暂存草稿时返回", example = "120")
    private Integer draftDuration;

}
