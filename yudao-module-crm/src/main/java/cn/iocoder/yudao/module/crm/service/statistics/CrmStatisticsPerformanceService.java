package cn.iocoder.yudao.module.crm.service.statistics;



import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.performance.CrmStatisticsPerformanceSummaryRespVO;

import java.util.List;

/**
 * CRM 员工业绩统计 Service 接口
 *
 * @author scholar
 */
public interface CrmStatisticsPerformanceService {

    /**
     * 查询合同数量统计
     *
     * 即员工签约合同数量分析，按月份统计，并带上上月、去年同月的数据
     *
     * @param performanceReqVO 排行参数
     * @return 员工签约合同数量排行分析
     */
    List<CrmStatisticsPerformanceRespVO> getContractCountPerformance(CrmStatisticsPerformanceReqVO performanceReqVO);

    /**
     * 查询合同金额统计
     *
     * 即员工签约合同金额分析，按月份统计，并带上上月、去年同月的数据
     *
     * @param performanceReqVO 排行参数
     * @return 员工签约合同金额分析
     */
    List<CrmStatisticsPerformanceRespVO> getContractPricePerformance(CrmStatisticsPerformanceReqVO performanceReqVO);

    /**
     * 查询回款金额统计
     *
     * 即员工获得回款金额分析，按月份统计，并带上上月、去年同月的数据
     *
     * @param performanceReqVO 排行参数
     * @return 员工获得回款金额分析
     */
    List<CrmStatisticsPerformanceRespVO> getReceivablePricePerformance(CrmStatisticsPerformanceReqVO performanceReqVO);

    /**
     * 查询合同汇总表
     *
     * 即员工合同汇总表，按月份统计合同数量、合同金额、回款金额和未回款金额
     *
     * @param performanceReqVO 排行参数
     * @return 员工合同汇总表
     */
    List<CrmStatisticsPerformanceSummaryRespVO> getContractSummary(CrmStatisticsPerformanceReqVO performanceReqVO);

}
