package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 数据源新增/修改 Request VO")
@Data
public class AjDataSourceSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "数据源编码，全局唯一，创建后不可修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql_ajreport")
    @NotBlank(message = "数据源编码不能为空")
    @Size(max = 100, message = "数据源编码长度不能超过 100")
    private String code;

    @Schema(description = "数据源名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "业务库")
    @NotBlank(message = "数据源名称不能为空")
    @Size(max = 100, message = "数据源名称长度不能超过 100")
    private String name;

    @Schema(description = "数据源描述", example = "订单业务库")
    @Size(max = 255, message = "数据源描述长度不能超过 255")
    private String description;

    @Schema(description = "数据源类型，创建后不可修改，参见 AjDataSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql")
    @NotBlank(message = "数据源类型不能为空")
    @Size(max = 50, message = "数据源类型长度不能超过 50")
    @InEnum(value = AjDataSourceTypeEnum.class, message = "数据源类型必须是 {value}")
    private String type;

    @Schema(description = "连接配置 JSON，直接以 JSON 原文存储。password 不回显，修改时需重新输入，留空即保存为空口令；HTTP 数据源第三方鉴权 auth 的请求头 header、请求体 body 同样不回显，修改时需重新输入",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"driverName\":\"com.mysql.cj.jdbc.Driver\"}")
    @NotBlank(message = "连接配置不能为空")
    @Size(max = AjDataSourceDO.CONFIG_MAX_LENGTH, message = "连接配置长度不能超过 {max}")
    @ToString.Exclude // 含口令，不进日志
    private String config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(value = CommonStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "版本号，修改时必填，取自详情", example = "1")
    private Integer version;

}
