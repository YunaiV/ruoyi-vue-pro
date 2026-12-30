package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.module.exam.enums.DictTypeConstants.PASS_STATUS;

@Schema(description = "管理后台 - 考试成绩 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ExamScoreRespVO {

    @Schema(description = "考生记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;
    @Schema(description = "考试名称", example = "年度安全生产考核")
    @ExcelProperty("考试名称")
    private String examinationName;

    @Schema(description = "考生用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;
    @Schema(description = "考生姓名", example = "芋道")
    @ExcelProperty("考生姓名")
    private String nickname;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;
    @Schema(description = "部门名称", example = "生产制造部")
    @ExcelProperty("所属部门")
    private String deptName;

    @Schema(description = "最终成绩；未出分时为空", example = "92")
    @ExcelProperty("最终成绩")
    private BigDecimal finalScore;

    @Schema(description = "考试满分", example = "100")
    @ExcelProperty("考试满分")
    private BigDecimal totalScore;

    @Schema(description = "及格分", example = "60")
    @ExcelProperty("及格分")
    private BigDecimal passScore;

    @Schema(description = "考核结果，参见 ExamPassStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "考核结果", converter = DictConvert.class)
    @DictFormat(PASS_STATUS)
    private Integer passStatus;

    @Schema(description = "已考次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("参考次数")
    private Integer attemptCount;

    @Schema(description = "最佳答卷编号，即按取分策略生效的答卷；未出分、违纪时为空", example = "1024")
    private Long bestAnswerId;

    @Schema(description = "最佳答卷的用时，单位：秒", example = "750")
    @ExcelProperty("用时（秒）")
    private Long usedSeconds;

    @Schema(description = "最佳答卷的切屏次数", example = "2")
    @ExcelProperty("切屏次数")
    private Integer switchCount;

    @Schema(description = "最佳答卷的交卷时间")
    @ExcelProperty("交卷时间")
    private LocalDateTime submitTime;

}
