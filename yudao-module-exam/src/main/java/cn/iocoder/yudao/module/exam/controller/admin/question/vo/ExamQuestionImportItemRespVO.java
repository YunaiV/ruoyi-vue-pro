package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 考试试题导入预检明细 Response VO")
@Data
public class ExamQuestionImportItemRespVO {

    @Schema(description = "起始行号，从 1 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer startLine;

    @Schema(description = "结束行号", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer endLine;

    @Schema(description = "知识点名称", example = "灭火器材")
    private String knowledgeName;

    @Schema(description = "解析出的试题", requiredMode = Schema.RequiredMode.REQUIRED)
    private ExamQuestionSaveReqVO question;

    @Schema(description = "是否疑似重复", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean duplicate = false;

    @Schema(description = "错误列表，为空表示通过", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> errors = new ArrayList<>();

}
