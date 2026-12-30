package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam;

import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试场次 Response VO")
@Data
public class ExamExaminationRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "1024")
    private Long categoryId;
    @Schema(description = "分类名称", example = "年度考核")
    private String categoryName;

    @Schema(description = "试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long paperId;
    @Schema(description = "试卷名称", example = "安全考核卷")
    private String paperName;

    @Schema(description = "考前须知", example = "请独立作答")
    private String notice;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "单次作答限时，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer durationMinutes;

    @Schema(description = "允许迟到时间，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer lateLimitMinutes;

    @Schema(description = "最短交卷时间，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer minSubmitMinutes;

    @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal fullScore;

    @Schema(description = "及格分数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private BigDecimal passScore;

    @Schema(description = "最多考试次数，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer maxAttempts;

    @Schema(description = "取分策略，参见 ExamScoreStrategyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer scoreStrategy;

    @Schema(description = "参考范围，参见 ExamScopeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer scopeType;

    @Schema(description = "参考范围部门编号数组，包含下级部门", example = "100,101")
    private List<Long> scopeDeptIds;

    @Schema(description = "参考范围用户编号数组", example = "1,2")
    private List<Long> scopeUserIds;

    @Schema(description = "是否需要考场口令", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean passwordRequired;

    @Schema(description = "阅卷人编号列表", example = "1,2")
    private List<Long> markerUserIds;

    @Schema(description = "是否匿名阅卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean anonymousMark;

    @Schema(description = "防作弊与乱序配置")
    private ExamExaminationDO.AntiCheatConfig antiCheatConfig;

    @Schema(description = "成绩公布策略，参见 ExamScoreVisibleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer scoreVisibleType;

    @Schema(description = "成绩公布时间")
    private LocalDateTime scorePublishTime;

    @Schema(description = "答案公布策略，参见 ExamStandardAnswerVisibleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer standardAnswerVisibleType;

    @Schema(description = "是否公布成绩排名", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean rankVisible;

    @Schema(description = "证书模板编号", example = "1024")
    private Long certificateTemplateId;
    @Schema(description = "证书模板名称", example = "安全结业证")
    private String certificateTemplateName;

    @Schema(description = "状态，参见 ExamExaminationStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "展示状态，参见 ExamExaminationDisplayStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer displayStatus;

    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    @Schema(description = "是否已暂停", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean paused;

    @Schema(description = "最近一次暂停时间")
    private LocalDateTime pauseTime;

    @Schema(description = "阅卷开始时间；为空表示不限制")
    private LocalDateTime markStartTime;

    @Schema(description = "阅卷截止时间；为空表示不限制")
    private LocalDateTime markEndTime;

    @Schema(description = "应考人数", example = "120")
    private Long candidateCount;

    @Schema(description = "答题中的答卷数", example = "34")
    private Long answeringCount;

    @Schema(description = "已交卷的答卷数", example = "68")
    private Long submittedCount;

    @Schema(description = "待阅卷的答卷数", example = "12")
    private Long markingCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
