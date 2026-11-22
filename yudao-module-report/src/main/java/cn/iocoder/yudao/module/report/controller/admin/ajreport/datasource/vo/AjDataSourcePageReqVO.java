package cn.iocoder.yudao.module.report.controller.admin.ajreport.datasource.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 数据源分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AjDataSourcePageReqVO extends PageParam {

    @Schema(description = "数据源编码，模糊匹配", example = "mysql_ajreport")
    private String code;

    @Schema(description = "数据源名称，模糊匹配", example = "业务库")
    private String name;

    @Schema(description = "数据源类型", example = "mysql")
    private String type;

}
