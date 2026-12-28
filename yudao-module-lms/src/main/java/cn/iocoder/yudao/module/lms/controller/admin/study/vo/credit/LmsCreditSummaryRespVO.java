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

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    @ExcelProperty("学员")
    private String nickname;

    @Schema(description = "部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    @ExcelProperty("部门")
    private String deptName;

    @Schema(description = "年度学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "36.5")
    @ExcelProperty("年度学分")
    private BigDecimal totalCredit;

}
