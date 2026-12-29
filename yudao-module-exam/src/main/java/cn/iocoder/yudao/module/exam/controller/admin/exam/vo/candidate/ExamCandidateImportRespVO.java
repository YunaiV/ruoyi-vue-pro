package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 考试考生导入 Response VO")
@Data
public class ExamCandidateImportRespVO {

    @Schema(description = "新增或恢复的考生列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"张三（zhangsan）\"]")
    private List<String> createNames;

    @Schema(description = "跳过的考生列表，已在名单中或文件内重复", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"李四（lisi）\"]")
    private List<String> skipNames;

    @Schema(description = "导入失败的集合，key 为行号与账号或手机号，value 为失败原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, String> failureNames;

}
