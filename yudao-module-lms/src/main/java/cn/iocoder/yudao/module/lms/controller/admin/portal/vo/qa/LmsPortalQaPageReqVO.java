package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学员端答疑分页 Request VO")
@Data
public class LmsPortalQaPageReqVO extends PageParam {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号，为空表示全部课时", example = "1024")
    private Long lessonId;

}
