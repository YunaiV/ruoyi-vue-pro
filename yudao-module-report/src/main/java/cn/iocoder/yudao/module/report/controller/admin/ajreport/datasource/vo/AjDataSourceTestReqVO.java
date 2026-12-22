package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 数据源测试连接 Request VO")
@Data
public class AjDataSourceTestReqVO {

    @Schema(description = "数据源类型，参见 AjDataSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql")
    @NotBlank(message = "数据源类型不能为空")
    @Size(max = 50, message = "数据源类型长度不能超过 50")
    @InEnum(value = AjDataSourceTypeEnum.class, message = "数据源类型必须是 {value}")
    private String type;

    @Schema(description = "连接配置 JSON；password 按提交的值测试，不沿用已保存的口令", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"driverName\":\"com.mysql.cj.jdbc.Driver\","
                    + "\"jdbcUrl\":\"jdbc:mysql://127.0.0.1:3306/db\",\"username\":\"root\",\"password\":\"\"}")
    @NotBlank(message = "连接配置不能为空")
    @Size(max = AjDataSourceDO.CONFIG_MAX_LENGTH, message = "连接配置长度不能超过 {max}")
    @ToString.Exclude // 含口令，不进日志
    private String config;

}
