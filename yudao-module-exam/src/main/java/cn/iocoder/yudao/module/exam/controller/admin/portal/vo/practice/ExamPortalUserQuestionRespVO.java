package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试中心的个人题本 Response VO")
@Data
public class ExamPortalUserQuestionRespVO {

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long questionId;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer questionType;

    @Schema(description = "题干的纯文本摘要；试题已删除时为空", example = "火警电话是？")
    private String stemText;

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long bankId;
    @Schema(description = "题库名称", example = "安全知识题库")
    private String bankName;

    @Schema(description = "是否错题", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean wrong;

    @Schema(description = "累计错误次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer wrongCount;

    @Schema(description = "错题重练的连对次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer rightStreak;

    @Schema(description = "错题重练连对多少次后，移出错题", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer wrongRemoveStreak;

    @Schema(description = "最近错误时间")
    private LocalDateTime lastWrongTime;

    @Schema(description = "最近错误来源，参见 ExamWrongSourceTypeEnum 枚举", example = "1")
    private Integer lastWrongSourceType;

    @Schema(description = "是否收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean favorite;

    // ========== 以下字段只在查询详情时返回 ==========

    @Schema(description = "题干", example = "火警电话是？")
    private String stem;

    @Schema(description = "多媒体配置")
    private ExamQuestionDO.MediaConfig mediaConfig;

    @Schema(description = "选项列表")
    private List<ExamQuestionDO.Option> options;

    @Schema(description = "标准答案")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "答案解析", example = "火警电话为 119")
    private String analysis;

}
