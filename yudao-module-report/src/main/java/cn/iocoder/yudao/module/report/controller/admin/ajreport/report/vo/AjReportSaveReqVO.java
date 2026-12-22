package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 报表新增/修改 Request VO")
@Data
public class AjReportSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "报表名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "销售大屏")
    @NotBlank(message = "报表名称不能为空")
    @Size(max = 100, message = "报表名称长度不能超过 100")
    private String name;

    @Schema(description = "报表编码，唯一，创建后不可修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "sales_screen")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String code;

    @Schema(description = "分组", example = "销售")
    @Size(max = 100, message = "分组长度不能超过 100")
    private String groupName;

    @Schema(description = "报表类型，创建后不可修改，参见 AjReportTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "screen")
    @NotBlank(message = "报表类型不能为空")
    @InEnum(value = AjReportTypeEnum.class, message = "报表类型必须是 {value}")
    private String type;

    @Schema(description = "缩略图，宿主文件服务返回的完整地址", example = "https://www.iocoder.cn/xx.png")
    @Size(max = 512, message = "缩略图地址长度不能超过 512")
    private String picUrl;

    @Schema(description = "报表描述", example = "销售数据大屏")
    @Size(max = 255, message = "报表描述长度不能超过 255")
    private String description;

    @Schema(description = "报表作者", example = "admin")
    @Size(max = 512, message = "报表作者长度不能超过 512")
    private String author;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "版本号，修改时必填，取自详情", example = "1")
    private Integer version;

    @Schema(description = "可见范围，参见 AjReportViewScopeEnum 枚举；修改时与两个名单都不传表示不修改可见范围", example = "0")
    @InEnum(value = AjReportViewScopeEnum.class, message = "可见范围必须是 {value}")
    private Integer viewScope;

    @Schema(description = "指定可见的用户编号", example = "[1, 100]")
    private List<Long> viewUserIds;

    @Schema(description = "指定可见的角色编号", example = "[2]")
    private List<Long> viewRoleIds;

}
