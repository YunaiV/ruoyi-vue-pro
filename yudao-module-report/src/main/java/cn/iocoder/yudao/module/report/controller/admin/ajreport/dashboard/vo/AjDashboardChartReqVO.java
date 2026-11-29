package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Map;

@Schema(description = "管理后台 - AJ 大屏图表取数 Request VO，对应 AJ-Report 的 ChartDto")
@Data
public class AjDashboardChartReqVO implements Serializable {

    @Schema(description = "图表类型；前端按它整形数据。普通取数（get-data）不按它区分；分页取数（get-data-page）用它确认是表格组件（widget-table）",
            example = "widget-barchart")
    private String chartType;

    @Schema(description = "数据集编码", example = "order_amount")
    private String setCode;

    @Schema(description = "查询参数")
    private Map<String, Object> contextData;

    @Schema(description = "图表属性：字段名 -> 属性，例如 xAxis-day")
    private Map<String, String> chartProperties;

    // ========== 时间轴的时间区间：contextData 同时带 startTime、endTime 时以 contextData 为准 ==========

    @Schema(description = "时间轴起点，格式 yyyy-MM-dd HH:mm:ss", example = "2024-01-01 00:00:00")
    private String startTime;

    @Schema(description = "时间轴终点，格式 yyyy-MM-dd HH:mm:ss", example = "2024-01-31 00:00:00")
    private String endTime;

}
