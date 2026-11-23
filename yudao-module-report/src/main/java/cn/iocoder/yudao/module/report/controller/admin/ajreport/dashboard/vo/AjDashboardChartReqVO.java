package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Map;

// TODO @AI：vo 不用类注释，都去掉下；controller 也不用类注释；
/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 大屏图表取数 Request VO，对应 AJ-Report 的 ChartDto")
@Data
public class AjDashboardChartReqVO implements Serializable {

    @Schema(description = "图表类型", example = "widget-barchart")
    private String chartType;
    @Schema(description = "数据集编码", example = "order_amount")
    private String setCode;
    @Schema(description = "查询参数")
    private Map<String, Object> contextData;
    @Schema(description = "图表属性：字段名 -> 属性，例如 xAxis-day")
    private Map<String, String> chartProperties;

    // TODO @AI：“以下是服务端处理时间轴的中间值，请求里不必带”，改成 === === 这种形式；然后下面不返回，最好 swagger 都标记下；

    // 以下是服务端处理时间轴的中间值，请求里不必带
    private String timeLineFiled;
    private String particles;
    private String dataTimeFormat;
    private String timeLineFormat;
    private int timeUnit;
    private String startTime;
    private String endTime;

}
