package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

@Schema(description = "管理后台 - LMS 年度学分汇总 Response VO")
@Data
@ExcelIgnoreUnannotated
public class LmsCreditSummaryRespVO {

    @Schema(description = "学员用户编号，按部门汇总时为空", example = "1")
    private Long userId;

    @Schema(description = "学员昵称，按部门汇总时为空", example = "张三")
    @ExcelProperty("学员")
    private String nickname;

    @Schema(description = "部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    @ExcelProperty("部门")
    private String deptName;

    @Schema(description = "学员人数", example = "10")
    @ExcelProperty("学员人数")
    private Integer userCount;

    @Schema(description = "达标人数", example = "8")
    @ExcelProperty("达标人数")
    private Integer reachedCount;

    @Schema(description = "年度学分", example = "36.5")
    @ExcelProperty("年度学分")
    private BigDecimal totalCredit;

    @Schema(description = "年度目标学分", example = "40")
    @ExcelProperty("年度目标")
    private BigDecimal targetCredit;

}
