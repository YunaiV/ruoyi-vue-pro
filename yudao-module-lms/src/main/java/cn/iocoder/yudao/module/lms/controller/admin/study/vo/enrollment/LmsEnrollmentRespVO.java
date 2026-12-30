package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.lms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 选课 Response VO")
@Data
@ExcelIgnoreUnannotated
public class LmsEnrollmentRespVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    @ExcelProperty("学员")
    private String nickname;

    @Schema(description = "选课时部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    @ExcelProperty("部门")
    private String deptName;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    @ExcelProperty("课程")
    private String courseName;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long planId;

    @Schema(description = "计划名称", example = "新员工入职培训")
    @ExcelProperty("培训计划")
    private String planName;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @ExcelProperty(value = "选课状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.ENROLLMENT_STATUS)
    private Integer status;

    @Schema(description = "进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    @ExcelProperty("进度（%）")
    private BigDecimal progress;

    @Schema(description = "完成课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    @ExcelProperty("完成课时数")
    private Integer finishedLessonCount;

    @Schema(description = "课时总数", example = "10")
    @ExcelProperty("课时总数")
    private Integer lessonCount;

    @Schema(description = "有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "3600")
    @ExcelProperty("有效学习时长（秒）")
    private Integer effectiveDuration;

    @Schema(description = "截止时间")
    @ExcelProperty("截止时间")
    private LocalDateTime deadline;

    @Schema(description = "首次学习时间")
    @ExcelProperty("首次学习时间")
    private LocalDateTime startTime;

    @Schema(description = "最近学习时间")
    @ExcelProperty("最近学习时间")
    private LocalDateTime lastStudyTime;

    @Schema(description = "完成时间")
    @ExcelProperty("完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "是否需要学员完课合规承诺", example = "true")
    private Boolean requireAcknowledgement;

    @Schema(description = "学员合规承诺确认时间")
    @ExcelProperty("合规承诺时间")
    private LocalDateTime acknowledgeTime;

    @Schema(description = "是否需要讲师当面签字核验", example = "true")
    private Boolean requireSignOff;

    @Schema(description = "讲师签字核验人用户编号", example = "1")
    private Long signOffUserId;

    @Schema(description = "讲师签字核验人昵称", example = "李四")
    @ExcelProperty("签字核验人")
    private String signOffUserNickname;

    @Schema(description = "讲师签字核验时间")
    @ExcelProperty("签字核验时间")
    private LocalDateTime signOffTime;

    @Schema(description = "选课时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("选课时间")
    private LocalDateTime createTime;

}
