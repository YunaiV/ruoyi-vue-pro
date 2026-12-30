package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.module.exam.enums.DictTypeConstants.PASS_STATUS;

@Schema(description = "管理后台 - 考试考生 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ExamCandidateRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道")
    @ExcelProperty("姓名")
    private String nickname;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;
    @Schema(description = "部门名称", example = "生产制造部")
    @ExcelProperty("部门")
    private String deptName;

    @Schema(description = "名单状态，参见 ExamCandidateStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "已考次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("已考次数")
    private Integer attemptCount;

    @Schema(description = "可考次数，包含个人加考次数；0 表示不限", example = "2")
    private Integer totalAttempts;

    @Schema(description = "最终成绩，未出分时为空", example = "92")
    @ExcelProperty("最终成绩")
    private BigDecimal finalScore;

    @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "考核结果", converter = DictConvert.class)
    @DictFormat(PASS_STATUS)
    private Integer passStatus;

    @Schema(description = "最近一次答卷编号", example = "1024")
    private Long lastAnswerId;

    @Schema(description = "最近一次答卷状态，参见 ExamAnswerStatusEnum 枚举", example = "4")
    private Integer lastAnswerStatus;

    @Schema(description = "最近一次答卷的成绩是否已公布，包含整场公布与单份公布", example = "false")
    private Boolean lastAnswerScorePublished;

    @Schema(description = "最近一次答卷的切屏次数", example = "2")
    @ExcelProperty("切屏次数")
    private Integer switchCount;

    @Schema(description = "个人加时，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty("个人加时（分钟）")
    private Integer extraMinutes;

    @Schema(description = "个人加考次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty("个人加考次数")
    private Integer extraAttempts;

    @Schema(description = "个人截止时间")
    @ExcelProperty("个人截止时间")
    private LocalDateTime customEndTime;

    @Schema(description = "调整原因", example = "设备故障")
    @ExcelProperty("调整原因")
    private String adjustReason;

}
