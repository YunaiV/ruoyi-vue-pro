package cn.iocoder.yudao.module.tms.service.finance.fee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.service.finance.fee.bo.TmsProfitStatRespBO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;

/**
 * TMS 毛利 Service 接口
 *
 * 单票毛利 = 订单应收 - 直属应付 - 共享应付均摊；共享应付按车上订单数实时均摊，账单级调差不计入
 *
 * @author 芋道源码
 */
public interface TmsProfitService {

    /**
     * 获得订单的单票毛利
     *
     * @param orderId 订单编号
     * @return 单票毛利
     */
    TmsProfitRespVO getOrderProfit(Long orderId);

    /**
     * 获得毛利分页
     *
     * @param pageReqVO 分页查询，维度为订单、派车单、货主
     * @return 毛利分页
     */
    PageResult<TmsProfitRespVO> getProfitPage(TmsProfitPageReqVO pageReqVO);

    /**
     * 获得派车单共享应付均摊到车上订单的成本
     *
     * @param tripIds 派车单编号数组
     * @return 均摊成本 Map，第一层 key 为派车单编号，第二层 key 为订单编号；同一派车单的合计等于共享应付
     */
    Map<Long, Map<Long, Long>> getAllocatedCostMap(Collection<Long> tripIds);

    /**
     * 获得毛利汇总
     *
     * @param startTime 订单创建开始时间，可为空
     * @param endTime 订单创建结束时间，可为空
     * @return 毛利汇总
     */
    TmsProfitStatRespBO getProfitStat(LocalDateTime startTime, LocalDateTime endTime);

}
