package cn.iocoder.yudao.module.mes.service.home;

import cn.iocoder.yudao.module.mes.controller.admin.home.vo.MesHomeProductionTrendRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.home.vo.MesHomeSummaryRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.home.vo.MesHomeWorkOrderStatusRespVO;

import java.util.List;

/**
 * MES 首页统计 Service 接口
 *
 * @author 芋道源码
 */
public interface MesHomeStatisticsService {

    /**
     * 查询首页汇总统计
     *
     * @return 汇总统计数据
     */
    MesHomeSummaryRespVO getHomeSummary();

    /**
     * 查询工单状态分布
     *
     * @return 各状态的工单数量列表
     */
    List<MesHomeWorkOrderStatusRespVO> getWorkOrderStatusDistribution();

    /**
     * 查询生产趋势（近 N 天）
     *
     * @param days 天数
     * @return 每天的产量数据
     */
    List<MesHomeProductionTrendRespVO> getProductionTrend(Integer days);

}
