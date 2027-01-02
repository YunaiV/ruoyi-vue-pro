package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 答卷导入 Response VO")
@Data
public class SurveyAnswerImportRespVO {

    @Schema(description = "总行数，不含表头、填写说明与空行", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer totalCount = 0;

    @Schema(description = "成功数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
    private Integer successCount = 0;

    @Schema(description = "跳过数量；同一文件重复上传时，已导入的行不再导入", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer skipCount = 0;

    @Schema(description = "失败数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer failureCount = 0;

    @Schema(description = "失败的行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Failure> failures = new ArrayList<>();

    @Schema(description = "没有导入的题目列表头，例如附件、矩阵与已删除的题目", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[\"3. 附件\"]")
    private List<String> ignoredHeads = new ArrayList<>();

    @Schema(description = "失败的行")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Failure {

        @Schema(description = "Excel 行号，从 1 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
        private Integer rowNum;

        @Schema(description = "失败原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "第 1 题「姓名」不能为空")
        private String reason;

    }

}
