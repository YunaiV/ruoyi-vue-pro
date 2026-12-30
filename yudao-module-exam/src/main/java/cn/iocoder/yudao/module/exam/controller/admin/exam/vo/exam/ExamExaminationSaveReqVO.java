package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试场次新增/修改 Request VO")
@Data
public class ExamExaminationSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    @NotBlank(message = "考试名称不能为空")
    @Size(max = 128, message = "考试名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "1024")
    private Long categoryId;

    @Schema(description = "试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试卷不能为空")
    private Long paperId;

    @Schema(description = "考前须知", example = "请独立作答")
    @Size(max = 5000, message = "考前须知长度不能超过 5000 个字符")
    private String notice;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开考时间不能为空")
    private LocalDateTime startTime;

    @Schema(description = "截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "截止时间不能为空")
    private LocalDateTime endTime;

    @Schema(description = "单次作答限时，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    @NotNull(message = "作答限时不能为空")
    @Min(value = 0, message = "作答限时不能小于 0")
    @Max(value = 1440, message = "作答限时不能大于 1440 分钟")
    private Integer durationMinutes;

    @Schema(description = "允许迟到时间，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "允许迟到时间不能为空")
    @Min(value = 0, message = "允许迟到时间不能小于 0")
    private Integer lateLimitMinutes;

    @Schema(description = "最短交卷时间，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "最短交卷时间不能为空")
    @Min(value = 0, message = "最短交卷时间不能小于 0")
    private Integer minSubmitMinutes;

    @Schema(description = "及格分数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    @NotNull(message = "及格分数不能为空")
    @DecimalMin(value = "0", message = "及格分数不能小于 0")
    @Digits(integer = 6, fraction = 2, message = "及格分数最多保留 2 位小数")
    private BigDecimal passScore;

    @Schema(description = "最多考试次数，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "最多考试次数不能为空")
    @Min(value = 0, message = "最多考试次数不能小于 0")
    @Max(value = 100, message = "最多考试次数不能大于 100")
    private Integer maxAttempts;

    @Schema(description = "取分策略，参见 ExamScoreStrategyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "取分策略不能为空")
    @InEnum(ExamScoreStrategyEnum.class)
    private Integer scoreStrategy;

    @Schema(description = "参考范围，参见 ExamScopeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "参考范围不能为空")
    @InEnum(ExamScopeTypeEnum.class)
    private Integer scopeType;

    @Schema(description = "参考范围部门编号数组，包含下级部门；参考范围为指定部门时必填", example = "100,101")
    private List<Long> scopeDeptIds;

    @Schema(description = "参考范围用户编号数组；参考范围为指定人员时必填", example = "1,2")
    private List<Long> scopeUserIds;

    @Schema(description = "是否需要考场口令", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否需要考场口令不能为空")
    private Boolean passwordRequired;

    @Schema(description = "考场口令；修改时为空表示不修改", example = "123456")
    @Size(max = 32, message = "考场口令长度不能超过 32 个字符")
    private String accessPassword;

    @Schema(description = "阅卷人编号列表", example = "1,2")
    @Size(max = 100, message = "阅卷人不能超过 100 个")
    private List<Long> markerUserIds;

    @Schema(description = "是否匿名阅卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否匿名阅卷不能为空")
    private Boolean anonymousMark;

    @Schema(description = "阅卷开始时间；为空表示不限制")
    private LocalDateTime markStartTime;

    @Schema(description = "阅卷截止时间；为空表示不限制")
    private LocalDateTime markEndTime;

    @Schema(description = "防作弊与乱序配置", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "防作弊配置不能为空")
    private ExamExaminationDO.AntiCheatConfig antiCheatConfig;

    @Schema(description = "成绩公布策略，参见 ExamScoreVisibleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "成绩公布策略不能为空")
    @InEnum(ExamScoreVisibleTypeEnum.class)
    private Integer scoreVisibleType;

    @Schema(description = "答案公布策略，参见 ExamStandardAnswerVisibleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "答案公布策略不能为空")
    @InEnum(ExamStandardAnswerVisibleTypeEnum.class)
    private Integer standardAnswerVisibleType;

    @Schema(description = "是否公布成绩排名；为空表示不公布", example = "true")
    private Boolean rankVisible;

    @Schema(description = "证书模板编号，为空表示不颁证", example = "1024")
    private Long certificateTemplateId;

    @AssertTrue(message = "截止时间必须晚于开考时间")
    @JsonIgnore
    public boolean isEndTimeValid() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return endTime.isAfter(startTime);
    }

    @AssertTrue(message = "阅卷截止时间必须晚于阅卷开始时间")
    @JsonIgnore
    public boolean isMarkEndTimeValid() {
        if (markStartTime == null || markEndTime == null) {
            return true;
        }
        return markEndTime.isAfter(markStartTime);
    }

    @AssertTrue(message = "作答限时不能大于考试的开放时长")
    @JsonIgnore
    public boolean isDurationMinutesValid() {
        if (!isTimeRangeValid() || durationMinutes == null) {
            return true;
        }
        return durationMinutes <= calculateOpenMinutes();
    }

    @AssertTrue(message = "最短交卷时间不能大于作答限时")
    @JsonIgnore
    public boolean isMinSubmitMinutesValid() {
        if (!isTimeRangeValid() || durationMinutes == null || minSubmitMinutes == null) {
            return true;
        }
        // 作答不限时，以考试的开放时长为准
        long answerMinutes = ObjUtil.equal(durationMinutes, ExamExaminationDO.UNLIMITED)
                ? calculateOpenMinutes() : durationMinutes;
        return minSubmitMinutes <= answerMinutes;
    }

    @AssertTrue(message = "允许迟到时间不能大于考试的开放时长")
    @JsonIgnore
    public boolean isLateLimitMinutesValid() {
        if (!isTimeRangeValid() || lateLimitMinutes == null) {
            return true;
        }
        return lateLimitMinutes <= calculateOpenMinutes();
    }

    @AssertTrue(message = "参考范围为指定部门或指定人员时，部门或人员不能为空")
    @JsonIgnore
    public boolean isScopeValid() {
        if (ObjUtil.equal(scopeType, ExamScopeTypeEnum.DEPT.getType())) {
            return CollUtil.isNotEmpty(scopeDeptIds);
        }
        if (ObjUtil.equal(scopeType, ExamScopeTypeEnum.USER.getType())) {
            return CollUtil.isNotEmpty(scopeUserIds);
        }
        return true;
    }

    /**
     * 开考、截止时间都已填写，且截止时间晚于开考时间；否则由 {@link #isEndTimeValid()} 或 @NotNull 提示，时长类校验跳过
     */
    private boolean isTimeRangeValid() {
        return startTime != null && endTime != null && endTime.isAfter(startTime);
    }

    /**
     * 计算考试的开放时长，单位：分钟
     */
    private long calculateOpenMinutes() {
        return Duration.between(startTime, endTime).toMinutes();
    }

}
