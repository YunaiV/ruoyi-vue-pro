package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 报表分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AjReportPageReqVO extends PageParam {

    @Schema(description = "报表名称，模糊匹配", example = "销售大屏")
    private String name;

    @Schema(description = "报表作者，模糊匹配", example = "admin")
    private String author;

    @Schema(description = "报表编码，模糊匹配", example = "sales_screen")
    private String code;

    @Schema(description = "报表类型，精确匹配，参见 AjReportTypeEnum 枚举", example = "screen")
    @InEnum(value = AjReportTypeEnum.class, message = "报表类型必须是 {value}")
    private String type;

}
