package cn.iocoder.yudao.module.tms.service.finance.fee;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCustomerCreditRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 费用流水 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsFeeService {

    // ==================== 人工费用 ====================

    /**
     * 录入费用；派车单的共享应付，可以采用协议价
     *
     * @param createReqVO 费用信息
     * @return 编号
     */
    Long createFee(@Valid TmsFeeCreateReqVO createReqVO);

    /**
     * 更新未入账的人工费用、派车应付
     *
     * @param updateReqVO 费用信息
     */
    void updateFee(@Valid TmsFeeUpdateReqVO updateReqVO);

    /**
     * 删除未入账的人工费用、派车应付
     *
     * @param id 编号
     */
    void deleteFee(Long id);

    // ==================== 系统费用 ====================

    /**
     * 保存订单应收运费：有则更新，运费为 0 时删除；大宗订单在回单核收时生成
     *
     * @param order 订单
     */
    void saveOrderFreightFee(TmsOrderDO order);

    /**
     * 删除订单应收运费，已入账时报错
     *
     * @param orderId 订单编号
     */
    void deleteOrderFreightFee(Long orderId);

    /**
     * 删除订单的全部费用，任一已入账时报错
     *
     * @param orderId 订单编号
     */
    void deleteFeeListByOrderId(Long orderId);

    /**
     * 创建派车单的干线应付
     *
     * @param trip 派车单
     * @param amount 金额，单位：分
     * @return 编号
     */
    Long createTripFreightFee(TmsTripDO trip, Long amount);

    /**
     * 删除派车单的应付，不含异常定责费用；任一已入账时报错
     *
     * @param tripId 派车单编号
     */
    void deleteFeeListByTripId(Long tripId);

    /**
     * 创建大宗回单的应收，按实收净重折算订单报价
     *
     * @param order 订单
     * @param trip 派车单
     * @param receiveWeight 实收净重，单位：吨
     * @param receiptId 回单编号
     * @return 编号
     */
    Long createBulkReceiptFee(TmsOrderDO order, TmsTripDO trip, BigDecimal receiveWeight, Long receiptId);

    /**
     * 删除大宗回单的应收，已入账时报错
     *
     * @param orderId 订单编号
     * @param tripId 派车单编号
     */
    void deleteBulkReceiptFee(Long orderId, Long tripId);

    /**
     * 创建异常定责的费用，不受回单核收限制
     *
     * @param fee 费用
     * @return 编号
     */
    Long createExceptionFee(TmsFeeDO fee);

    /**
     * 更新未入账的费用，已入账时报错
     *
     * @param updateObj 费用
     */
    void updateUnbilledFee(TmsFeeDO updateObj);

    /**
     * 删除未入账的费用，已入账时报错
     *
     * @param id 编号
     */
    void deleteUnbilledFee(Long id);

    /**
     * 将未入账的费用归入对账单，已入账的费用不更新
     *
     * @param ids 编号数组
     * @param statementId 对账单编号
     * @return 更新行数
     */
    int updateFeeListStatementId(Collection<Long> ids, Long statementId);

    /**
     * 从对账单释放费用，恢复为未入账
     *
     * @param ids 编号数组
     * @param statementId 对账单编号
     */
    void updateFeeListStatementIdToNull(Collection<Long> ids, Long statementId);

    // ==================== 查询 ====================

    /**
     * 校验费用存在
     *
     * @param id 编号
     * @return 费用
     */
    TmsFeeDO validateFeeExists(Long id);

    /**
     * 获得费用
     *
     * @param id 编号
     * @return 费用
     */
    TmsFeeDO getFee(Long id);

    /**
     * 获得费用分页
     *
     * @param pageReqVO 分页查询
     * @return 费用分页
     */
    PageResult<TmsFeeDO> getFeePage(TmsFeePageReqVO pageReqVO);

    /**
     * 获得费用汇总
     *
     * @param reqVO 查询条件
     * @return 费用汇总
     */
    TmsFeeSummaryRespVO getFeeSummary(TmsFeePageReqVO reqVO);

    /**
     * 获得费用列表
     *
     * @param ids 编号数组
     * @return 费用列表
     */
    List<TmsFeeDO> getFeeList(Collection<Long> ids);

    /**
     * 获得费用 Map
     *
     * @param ids 编号数组
     * @return 费用 Map，key 为编号
     */
    default Map<Long, TmsFeeDO> getFeeMap(Collection<Long> ids) {
        return convertMap(getFeeList(ids), TmsFeeDO::getId);
    }

    /**
     * 获得异常定责的费用列表
     *
     * @param exceptionIds 异常编号数组
     * @return 费用列表
     */
    List<TmsFeeDO> getFeeListByExceptionIds(Collection<Long> exceptionIds);

    /**
     * 获得异常定责的费用 Map
     *
     * @param exceptionIds 异常编号数组
     * @return 费用 Map，key 为异常编号
     */
    default Map<Long, List<TmsFeeDO>> getFeeMapByExceptionIds(Collection<Long> exceptionIds) {
        return convertMultiMap(getFeeListByExceptionIds(exceptionIds), TmsFeeDO::getSourceId);
    }

    /**
     * 获得往来方未入账的费用列表
     *
     * @param direction 方向
     * @param partyType 往来方类型
     * @param partyId 往来方编号，可为空
     * @param endTime 发生时间上限
     * @return 费用列表
     */
    List<TmsFeeDO> getUnbilledFeeList(Integer direction, Integer partyType, Long partyId, LocalDateTime endTime);

    /**
     * 获得派车单的共享应付列表
     *
     * @param tripIds 派车单编号数组
     * @return 费用列表
     */
    List<TmsFeeDO> getSharedFeeListByTripIds(Collection<Long> tripIds);

    /**
     * 获得派车单的共享应付 Map
     *
     * @param tripIds 派车单编号数组
     * @return 费用 Map，key 为派车单编号
     */
    default Map<Long, List<TmsFeeDO>> getSharedFeeMapByTripIds(Collection<Long> tripIds) {
        return convertMultiMap(getSharedFeeListByTripIds(tripIds), TmsFeeDO::getTripId);
    }

    /**
     * 获得派车单的全部应付列表
     *
     * @param tripId 派车单编号
     * @return 费用列表
     */
    List<TmsFeeDO> getPayableFeeListByTripId(Long tripId);

    /**
     * 获得派车单未入账的干线应付
     *
     * @param tripId 派车单编号
     * @return 费用，不存在或已入账时返回 null
     */
    TmsFeeDO getUnbilledTripFreightFee(Long tripId);

    /**
     * 获得订单或派车单的费用列表
     *
     * @param orderIds 订单编号数组
     * @param tripIds 派车单编号数组
     * @return 费用列表
     */
    List<TmsFeeDO> getFeeListByOrderIdsOrTripIds(Collection<Long> orderIds, Collection<Long> tripIds);

    /**
     * 获得订单的费用列表
     *
     * @param orderIds 订单编号数组
     * @param direction 方向，可为空
     * @return 费用列表
     */
    List<TmsFeeDO> getFeeListByOrderIds(Collection<Long> orderIds, Integer direction);

    /**
     * 获得订单的费用 Map
     *
     * @param orderIds 订单编号数组
     * @param direction 方向，可为空
     * @return 费用 Map，key 为订单编号
     */
    default Map<Long, List<TmsFeeDO>> getFeeMapByOrderIds(Collection<Long> orderIds, Integer direction) {
        return convertMultiMap(getFeeListByOrderIds(orderIds, direction), TmsFeeDO::getOrderId);
    }

    /**
     * 获得往来方名称 Map
     *
     * @param partyKeys 往来方 key 数组，格式为“类型_编号”
     * @return 往来方名称 Map
     */
    Map<String, String> getPartyNameMap(Collection<String> partyKeys);

    /**
     * 获得往来方名称，不存在时报错
     *
     * @param partyType 往来方类型
     * @param partyId 往来方编号
     * @return 往来方名称，超过 64 个字符时截断
     */
    String getPartyName(Integer partyType, Long partyId);

    /**
     * 获得货主的授信使用情况；超额只预警，不拦截
     *
     * @param customerId 货主编号
     * @return 授信使用情况
     */
    TmsOrderCustomerCreditRespVO getCustomerCredit(Long customerId);

    /**
     * 获得往来方费用数量
     *
     * @param partyType 往来方类型
     * @param partyId 往来方编号
     * @return 费用数量
     */
    Long getFeeCountByParty(Integer partyType, Long partyId);

}
