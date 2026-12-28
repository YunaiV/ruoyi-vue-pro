package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.ExcelColumnSelect;
import cn.iocoder.yudao.module.exam.enums.DictTypeConstants;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

@Data
@ExcelIgnoreUnannotated
public class ExamQuestionImportExcelVO {

    @ExcelProperty("题型")
    @ExcelColumnSelect(dictType = DictTypeConstants.QUESTION_TYPE)
    private String type;

    @ExcelProperty("难度")
    @ExcelColumnSelect(dictType = DictTypeConstants.QUESTION_DIFFICULTY)
    private String difficulty;

    @ExcelProperty("知识点")
    private String knowledgeName;

    @ExcelProperty("默认分值")
    private String defaultScore;

    @ExcelProperty("题干")
    private String stem;

    @ExcelProperty("选项 A")
    private String optionA;

    @ExcelProperty("选项 B")
    private String optionB;

    @ExcelProperty("选项 C")
    private String optionC;

    @ExcelProperty("选项 D")
    private String optionD;

    @ExcelProperty("选项 E")
    private String optionE;

    @ExcelProperty("选项 F")
    private String optionF;

    @ExcelProperty("标准答案")
    private String answer;

    @ExcelProperty("判分规则")
    private String scoreRule;

    @ExcelProperty("允许附件")
    private String allowAttachment;

    @ExcelProperty("答案解析")
    private String analysis;

}
