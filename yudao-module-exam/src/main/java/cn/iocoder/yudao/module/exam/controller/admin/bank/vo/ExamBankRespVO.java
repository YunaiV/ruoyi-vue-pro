package cn.iocoder.yudao.module.exam.controller.admin.bank.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.exam.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试题库 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ExamBankRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("题库编号")
    private Long id;

    @Schema(description = "题库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防题库")
    @ExcelProperty("题库名称")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "1024")
    private Long categoryId;
    @Schema(description = "分类名称", example = "安全生产")
    @ExcelProperty("所属分类")
    private String categoryName;

    @Schema(description = "归属部门编号", example = "100")
    private Long deptId;
    @Schema(description = "归属部门名称", example = "安全部")
    @ExcelProperty("归属部门")
    private String deptName;

    @Schema(description = "启用试题数", example = "128")
    @ExcelProperty("启用题数")
    private Long questionCount;

    @Schema(description = "参考资料数，包含停用的参考资料", example = "6")
    private Long documentCount;

    @Schema(description = "是否开放刷题", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @ExcelProperty(value = "开放刷题", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.BOOLEAN_STRING)
    private Boolean practiceEnabled;

    @Schema(description = "开放刷题的部门编号列表，与用户编号列表都为空时表示全员", example = "[100, 101]")
    private List<Long> practiceDeptIds;

    @Schema(description = "开放刷题的用户编号列表，与部门编号列表都为空时表示全员", example = "[1, 104]")
    private List<Long> practiceUserIds;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "备注", example = "安全部维护")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
