package cn.iocoder.yudao.module.lms.controller.admin.home.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * LMS 培训运营汇总 Excel VO
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@ExcelIgnoreUnannotated
public class LmsHomeReportExcelVO {

    @ExcelProperty("类别")
    private String category;

    @ExcelProperty("对象")
    private String target;

    @ExcelProperty("指标")
    private String metric;

    @ExcelProperty("数值")
    private BigDecimal value;

}
