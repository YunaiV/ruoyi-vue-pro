package cn.iocoder.yudao.module.report.service.ajreport.dashboard.chart;

import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Component;

import java.util.List;

// TODO @AI：这个类的作用是啥，有点怪？
/**
 * 柱线混合图图表的数据策略，移植自 AJ-Report 的 BarLineChartServiceImpl：数据原样返回，由前端设计器渲染
 *
 * @author 芋道源码
 */
@Component
public class AjBarLineChartServiceImpl implements AjChartStrategy {

    @Override
    public String type() {
        return "widget-barlinechart";
    }

    @Override
    public Object transform(AjDashboardChartReqVO dto, List<JSONObject> data) {
        return data;
    }

}
