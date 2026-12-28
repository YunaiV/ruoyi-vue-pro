package cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.common.validation.Mobile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 讲师新增/修改 Request VO")
@Data
public class LmsLecturerSaveReqVO {

    @Schema(description = "讲师编号", example = "1024")
    private Long id;

    @Schema(description = "后台用户编号，为空表示外聘讲师", example = "1")
    private Long userId;

    @Schema(description = "讲师姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    @NotBlank(message = "讲师姓名不能为空")
    @Size(max = 64, message = "讲师姓名长度不能超过 64 个字符")
    private String name;

    @Schema(description = "联系电话", example = "15601691300")
    @Mobile
    @Size(max = 20, message = "联系电话长度不能超过 20 个字符")
    private String mobile;

    @Schema(description = "职位或头衔", example = "高级讲师")
    @Size(max = 64, message = "职位或头衔长度不能超过 64 个字符")
    private String position;

    @Schema(description = "头像地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "头像地址长度不能超过 512 个字符")
    private String avatar;

    @Schema(description = "讲师介绍", example = "十年授课经验")
    @Size(max = 1024, message = "讲师介绍长度不能超过 1024 个字符")
    private String introduction;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "显示顺序不能为空")
    @Min(value = 0, message = "显示顺序不能小于 0")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

}
