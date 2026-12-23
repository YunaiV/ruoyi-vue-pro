package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - AJ 大屏图表取数 Request VO，对应 AJ-Report 的 ChartDto")
@Data
public class AjDashboardGetDataReqVO implements Serializable {

    @Schema(description = "报表编码：登录取数必填，用来校验可见范围和数据集归属；匿名分享由分享记录确定报表，忽略它", example = "sales_screen")
    private String reportCode;

    @Schema(description = "图表类型；前端按它整形数据。普通取数（get-data）不按它区分；分页取数（get-data-page）用它确认是表格组件（widget-table）",
            example = "widget-barchart")
    private String chartType;

    @Schema(description = "数据集编码", example = "order_amount")
    private String setCode;

    @Schema(description = "查询参数")
    private Map<String, Object> contextData;

    @Schema(description = "图表属性：字段名 -> 属性，例如 xAxis-day")
    private Map<String, String> chartProperties;

    @Schema(description = "时间轴的时间区间：[起点, 终点]；contextData 同时带 startTime、endTime 时以 contextData 为准",
            example = "[1704067200000, 1706630400000]")
    @Size(min = 2, max = 2, message = "时间轴的时间区间格式不正确")
    private LocalDateTime[] times;

}
