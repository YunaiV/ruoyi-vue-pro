package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课程更新状态 Request VO")
@Data
public class LmsCourseUpdateStatusReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long id;

    @Schema(description = "课程状态，参见 LmsCourseStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "课程状态不能为空")
    @InEnum(value = LmsCourseStatusEnum.class, message = "课程状态必须是 {value}")
    private Integer status;

}
