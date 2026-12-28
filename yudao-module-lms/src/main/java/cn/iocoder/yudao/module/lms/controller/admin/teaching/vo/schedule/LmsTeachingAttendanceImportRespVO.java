package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 直播参会导入 Response VO")
@Data
public class LmsTeachingAttendanceImportRespVO {

    @Schema(description = "导入成功的人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer successCount;

    @Schema(description = "导入失败的原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"第 2 行：未匹配到在训学员\"]")
    private List<String> failureMessages;

}
