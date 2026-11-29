package cn.iocoder.yudao.module.ai1.service.usage;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageMyRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.usage.vo.AiUsageTrendRespVO;

import java.util.List;

/**
 * AI 用量分析 Service 接口
 *
 * @author 芋道源码
 */
public interface AiUsageService {

    /**
     * 获得用量汇总
     *
     * @param reqVO 筛选条件
     * @return 用量汇总；范围内无记录时各计数为 0
     */
    AiUsageSummaryRespVO getUsageSummary(AiUsageReqVO reqVO);

    /**
     * 获得用量趋势：默认按日，可按小时；没有数据的日期或小时计数补 0、缓存命中率为空
     *
     * 未传时间范围时默认最近 7 天；时间点超过 1000 个时不补零，只返回有数据的时间点
     *
     * @param reqVO 筛选条件
     * @return 按时间升序的趋势
     */
    List<AiUsageTrendRespVO> getUsageTrendList(AiUsageReqVO reqVO);

    /**
     * 获得用量明细分页：按用户、Agent、模型或日期分组
     *
     * 消息侧与请求侧任一出现的分组都会返回；默认按消息数倒序，按日期分组时按日期倒序
     *
     * @param reqVO 筛选条件、维度与分页参数；pageSize 为 -1 时不分页
     * @return 用量明细分页
     */
    PageResult<AiUsageDetailRespVO> getUsageDetailPage(AiUsageReqVO reqVO);

    /**
     * 获得【我的】使用概览：只统计指定用户，复用用量分析的汇总、按日趋势、按 Agent 明细
     *
     * 时间范围为含今天的最近 days 天，上一周期为紧邻的前 days 天
     *
     * @param userId 用户编号，调用方传入当前登录用户
     * @param days   统计天数，含今天
     * @return 使用概览
     */
    AiUsageMyRespVO getUsageMy(Long userId, Integer days);

}
