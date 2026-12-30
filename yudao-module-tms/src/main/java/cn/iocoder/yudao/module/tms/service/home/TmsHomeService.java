package cn.iocoder.yudao.module.tms.service.home;

import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeFinanceRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeSummaryRespVO;

import java.util.List;

/**
 * TMS 首页 Service 接口
 *
 * 统计口径为租户全量，实时查询
 *
 * @author 芋道源码
 */
public interface TmsHomeService {

    /**
     * 获得运营待办统计；包含证照预警列表，过期优先，最多 10 条
     *
     * @return 运营待办统计
     */
    TmsHomeSummaryRespVO getHomeSummary();

    /**
     * 获得近几个月的经营趋势
     *
     * @param months 月数，包含本月
     * @return 经营趋势，按月份升序
     */
    List<TmsHomeFinanceRespVO> getFinanceTrend(Integer months);

}
