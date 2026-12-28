package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.lms.enums.DictTypeConstants;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class LmsEnrollmentExcelVO {

    @ExcelProperty("学员")
    private String nickname;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("课程")
    private String courseName;

    @ExcelProperty("培训计划")
    private String planName;

    @ExcelProperty(value = "选课状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.ENROLLMENT_STATUS)
    private Integer status;

    @ExcelProperty("进度（%）")
    private BigDecimal progress;

    @ExcelProperty("完成课时数")
    private Integer finishedLessonCount;

    @ExcelProperty("课时总数")
    private Integer lessonCount;

    @ExcelProperty("有效学习时长（秒）")
    private Integer effectiveDuration;

    @ExcelProperty("截止时间")
    private LocalDateTime deadline;

    @ExcelProperty("首次学习时间")
    private LocalDateTime startTime;

    @ExcelProperty("最近学习时间")
    private LocalDateTime lastStudyTime;

    @ExcelProperty("完成时间")
    private LocalDateTime finishTime;

    @ExcelProperty("选课时间")
    private LocalDateTime createTime;

}
