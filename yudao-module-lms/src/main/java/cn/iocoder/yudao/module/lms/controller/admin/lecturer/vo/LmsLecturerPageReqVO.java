package cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 讲师分页 Request VO")
@Data
public class LmsLecturerPageReqVO extends PageParam {

    @Schema(description = "讲师姓名，模糊匹配", example = "张")
    private String name;

    @Schema(description = "是否外聘讲师", example = "false")
    private Boolean external;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

}
