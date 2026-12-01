package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 打印模板分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AjPrintPageReqVO extends PageParam {

    @Schema(description = "模板名称，模糊匹配", example = "发货单")
    private String name;

    @Schema(description = "模板编码，模糊匹配", example = "delivery")
    private String code;

}
