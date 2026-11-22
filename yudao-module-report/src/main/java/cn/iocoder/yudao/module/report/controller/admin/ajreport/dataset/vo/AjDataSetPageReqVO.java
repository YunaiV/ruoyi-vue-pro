package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AjDataSetPageReqVO extends PageParam {

    @Schema(description = "数据集编码，模糊匹配", example = "order_list")
    private String code;

    @Schema(description = "数据集名称，模糊匹配", example = "订单列表")
    private String name;

    @Schema(description = "数据源编码，精确匹配", example = "mysql_ajreport")
    private String sourceCode;

    @Schema(description = "数据集类型，精确匹配：sql、http", example = "sql")
    private String type;

}
