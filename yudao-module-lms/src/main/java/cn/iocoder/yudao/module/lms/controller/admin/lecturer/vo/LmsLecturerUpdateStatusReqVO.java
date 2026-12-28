package cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 讲师更新状态 Request VO")
@Data
public class LmsLecturerUpdateStatusReqVO {

    @Schema(description = "讲师编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "讲师编号不能为空")
    private Long id;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

}
