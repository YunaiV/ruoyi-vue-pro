package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate;

import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

@Data
@ExcelIgnoreUnannotated
public class ExamCandidateImportExcelVO {

    @ExcelProperty("登录账号")
    private String username;

    @ExcelProperty("手机号")
    private String mobile;

    @ExcelProperty("姓名（选填）")
    private String nickname; // 仅方便导入者核对，不参与匹配

}
