package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

@Data
@ExcelIgnoreUnannotated
public class ExamQuestionImportErrorExcelVO extends ExamQuestionImportExcelVO {

    @ExcelProperty("错误原因")
    private String errorMessage;

}
