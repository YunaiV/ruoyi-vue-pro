package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Schema(description = "管理后台 - 内部问卷 OCR 识图填表 Request VO")
@Data
public class SurveyPortalOcrRecognizeReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "打开表单时的版本号，不传时按当前线上版本校验", example = "1")
    private Integer version;

    @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q1")
    @NotBlank(message = "题目不能为空")
    private String questionKey;

    @Schema(description = "图片", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "图片不能为空")
    private MultipartFile file;

}
