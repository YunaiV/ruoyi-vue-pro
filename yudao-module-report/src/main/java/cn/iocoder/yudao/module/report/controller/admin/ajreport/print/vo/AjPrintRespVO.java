package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AJ 打印模板 Response VO")
@Data
public class AjPrintRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "模板编码", example = "delivery_note")
    private String code;

    @Schema(description = "模板名称", example = "发货单")
    private String name;

    @Schema(description = "模板内容 JSON；分页列表不返回",
            example = "{\"paper\":{\"width\":210,\"height\":297},"
                    + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},\"options\":{\"field\":\"order.orderNo\"}}]}]}}")
    private String content;

    @Schema(description = "关联的数据集编码；为空时数据只由调用方传入", example = "order_list")
    private String setCode;

    @Schema(description = "备注", example = "你猜")
    private String remark;

    @Schema(description = "版本号", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
