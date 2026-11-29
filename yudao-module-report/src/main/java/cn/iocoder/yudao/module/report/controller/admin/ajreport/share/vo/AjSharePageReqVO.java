package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 报表分享分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AjSharePageReqVO extends PageParam {

    @Schema(description = "分享编码，等值匹配", example = "aB3dE5gH")
    private String code;

    @Schema(description = "报表编码，模糊匹配", example = "sales_screen")
    private String reportCode;

    @Schema(description = "报表名称，模糊匹配", example = "销售大屏")
    private String reportName;

    @Schema(description = "有效天数，等值匹配；参见 report_aj_share_valid_days 数据字典", example = "7")
    private Integer validDays;

}
