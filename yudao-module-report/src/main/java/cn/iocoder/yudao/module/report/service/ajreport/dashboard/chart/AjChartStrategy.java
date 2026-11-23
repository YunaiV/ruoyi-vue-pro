package cn.iocoder.yudao.module.report.service.ajreport.dashboard.chart;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import com.alibaba.fastjson.JSONObject;

import java.util.List;

// TODO @AI：这个类的作用是啥，有点怪？
/**
 * 图表数据策略，移植自 AJ-Report 的 ChartStrategy
 *
 * @author 芋道源码
 */
public interface AjChartStrategy {

    /**
     * @return 适用的图表类型，多个以竖线分隔，例如 widget-piechart|widget-funnel
     */
    String type();

    /**
     * 把数据集的取数结果转换成图表需要的数据
     *
     * @param dto  取数请求
     * @param data 取数结果
     * @return 图表数据
     */
    Object transform(AjDashboardChartReqVO dto, List<JSONObject> data);

}
