package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AJ 数据源 Response VO")
@Data
@Accessors(chain = true)
public class AjDataSourceRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "数据源编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql_ajreport")
    private String code;

    @Schema(description = "数据源名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "业务库")
    private String name;

    @Schema(description = "数据源描述", example = "订单业务库")
    private String description;

    @Schema(description = "数据源类型，参见 AjDataSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "mysql")
    private String type;

    @Schema(description = "连接配置 JSON（库里直接以 JSON 原文存储）：password 始终为空串；有详情查询权限即返回 HTTP 类请求头 header、请求体 body 的原文；HTTP 数据源第三方鉴权 auth 的请求头 header、请求体 body（账号、密钥）同 password 为空串。分页不返回",
            example = "{\"driverName\":\"com.mysql.cj.jdbc.Driver\","
                    + "\"jdbcUrl\":\"jdbc:mysql://127.0.0.1:3306/db\",\"username\":\"root\",\"password\":\"\"}")
    private String config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    @Schema(description = "版本号，修改时带回", example = "1")
    private Integer version;

}
