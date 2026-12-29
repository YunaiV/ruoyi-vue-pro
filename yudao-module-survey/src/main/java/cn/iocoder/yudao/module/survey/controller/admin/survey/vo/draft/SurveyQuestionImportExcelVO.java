package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.framework.excel.core.annotations.ExcelColumnSelect;
import cn.iocoder.yudao.module.survey.framework.excel.core.SurveyQuestionTypeSelectFunction;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;

@Schema(description = "管理后台 - 问卷题目导入 Excel VO")
@Data
public class SurveyQuestionImportExcelVO {

    @Schema(description = "题型名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "单选")
    @ExcelProperty("题型")
    @ExcelColumnSelect(functionName = SurveyQuestionTypeSelectFunction.NAME)
    private String typeName;

    @Schema(description = "题目标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您对本次服务是否满意？")
    @ExcelProperty("题目标题")
    private String title;

    @Schema(description = "题目说明", example = "选填")
    @ExcelProperty("题目说明")
    private String description;

    @Schema(description = "是否必填", example = "是")
    @ExcelProperty("是否必填（是/否）")
    private String required;

    @Schema(description = "选项，每行一个；矩阵题为列")
    @ExcelProperty("选项（单元格内换行分隔，矩阵题为列）")
    private String options;

    @Schema(description = "矩阵行，每行一个")
    @ExcelProperty("矩阵行（单元格内换行分隔）")
    private String rows;

    @Schema(description = "最小值", example = "1")
    @ExcelProperty("最小值")
    private String min;

    @Schema(description = "最大值", example = "5")
    @ExcelProperty("最大值")
    private String max;

}
