package cn.iocoder.yudao.module.tms.service.order;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportExcelVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 运输订单 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsOrderService {

    /**
     * 单次导入的最大行数
     */
    int IMPORT_MAX_ROW_COUNT = 1000;

    /**
     * 创建运输订单；货主自建的订单先进入待受理，其它来源直接进入待调度
     *
     * @param createReqVO 创建信息
     * @param sourceType 订单来源
     * @return 编号
     */
    Long createOrder(@Valid TmsOrderSaveReqVO createReqVO, TmsOrderSourceTypeEnum sourceType);

    /**
     * 更新运输订单；待受理、待调度时可修改全部信息，其它状态只更新内部备注
     *
     * @param updateReqVO 更新信息
     */
    void updateOrder(@Valid TmsOrderSaveReqVO updateReqVO);

    /**
     * 货主更新自建订单，只支持待受理的订单，不影响内部备注和报价
     *
     * @param updateReqVO 更新信息
     */
    void updateShipperOrder(@Valid TmsOrderSaveReqVO updateReqVO);

    /**
     * 受理货主自建订单，进入待调度
     *
     * @param reqVO 受理信息
     */
    void acceptOrder(@Valid TmsOrderAcceptReqVO reqVO);

    /**
     * 取消订单；部分调度的订单，结清剩余未派量
     *
     * @param reqVO 取消信息
     */
    void cancelOrder(@Valid TmsOrderCancelReqVO reqVO);

    /**
     * 货主取消自建订单，只支持待受理的订单
     *
     * @param id 编号
     * @param cancelReason 取消原因
     */
    void cancelShipperOrder(Long id, String cancelReason);

    /**
     * 删除订单，只支持从未派车、未入账的订单
     *
     * @param id 编号
     */
    void deleteOrder(Long id);

    /**
     * 导入订单，每个订单独立事务
     *
     * @param importOrders 导入的数据，一行一条货物
     * @return 导入结果
     */
    TmsOrderImportRespVO importOrderList(List<TmsOrderImportExcelVO> importOrders);

    /**
     * 增减订单的已派主计量，防止超派
     *
     * @param id 编号
     * @param deltaMeasure 增量，减少时为负数
     */
    void updateOrderDispatchedMeasure(Long id, BigDecimal deltaMeasure);

    /**
     * 按配载、发车、签收事实，重新计算订单状态
     *
     * @param ids 编号数组
     */
    void refreshOrderStatus(Collection<Long> ids);

    /**
     * 更新订单的应收结算状态，仅由对账核销调用
     *
     * @param id 编号
     * @param settlementStatus 结算状态
     */
    void updateOrderSettlementStatus(Long id, Integer settlementStatus);

    /**
     * 按编号升序锁定订单
     *
     * @param ids 编号数组
     * @return 订单列表
     */
    List<TmsOrderDO> lockOrderList(Collection<Long> ids);

    /**
     * 校验订单存在
     *
     * @param id 编号
     * @return 订单
     */
    TmsOrderDO validateOrderExists(Long id);

    /**
     * 获得订单
     *
     * @param id 编号
     * @return 订单
     */
    TmsOrderDO getOrder(Long id);

    /**
     * 获得订单分页
     *
     * @param pageReqVO 分页查询
     * @return 订单分页
     */
    PageResult<TmsOrderDO> getOrderPage(TmsOrderPageReqVO pageReqVO);

    /**
     * 获得各状态的订单数量
     *
     * @param reqVO 查询条件，忽略状态
     * @return 订单数量 Map，key 为状态
     */
    Map<Integer, Long> getOrderStatusCount(TmsOrderPageReqVO reqVO);

    /**
     * 获得待派订单分页，默认查询待调度、部分调度的订单
     *
     * @param pageReqVO 分页查询
     * @return 订单分页
     */
    PageResult<TmsOrderDO> getDispatchOrderPage(TmsDispatchOrderPageReqVO pageReqVO);

    /**
     * 获得货主端的订单分页
     *
     * @param pageParam 分页参数
     * @param customerId 货主编号
     * @param keyword 订单号或委托单号
     * @param receiverName 收货方
     * @param createTime 创建时间
     * @param statuses 订单状态数组，为空时不过滤
     * @return 订单分页
     */
    PageResult<TmsOrderDO> getPortalOrderPage(PageParam pageParam, Long customerId, String keyword,
                                              String receiverName, LocalDateTime[] createTime,
                                              Collection<Integer> statuses);

    /**
     * 获得订单列表
     *
     * @param ids 编号数组
     * @return 订单列表
     */
    List<TmsOrderDO> getOrderList(Collection<Long> ids);

    /**
     * 获得订单 Map
     *
     * @param ids 编号数组
     * @return 订单 Map，key 为编号
     */
    default Map<Long, TmsOrderDO> getOrderMap(Collection<Long> ids) {
        return convertMap(getOrderList(ids), TmsOrderDO::getId);
    }

    /**
     * 按订单号模糊查询订单编号，用于其它单据按订单号搜索
     *
     * @param no 订单号
     * @return 订单编号集合；订单号为空时返回 null
     */
    Set<Long> getOrderIdsByNo(String no);

    /**
     * 获得订单货物明细列表
     *
     * @param orderIds 订单编号数组
     * @return 货物明细列表
     */
    List<TmsOrderItemDO> getOrderItemList(Collection<Long> orderIds);

    /**
     * 获得订单货物明细 Map
     *
     * @param orderIds 订单编号数组
     * @return 货物明细 Map，key 为订单编号
     */
    default Map<Long, List<TmsOrderItemDO>> getOrderItemMapByOrderIds(Collection<Long> orderIds) {
        return convertMultiMap(getOrderItemList(orderIds), TmsOrderItemDO::getOrderId);
    }

    /**
     * 获得货主的订单数量
     *
     * @param customerId 货主编号
     * @return 订单数量
     */
    Long getOrderCountByCustomerId(Long customerId);

    /**
     * 获得使用价格协议的订单数量
     *
     * @param priceAgreementId 价格协议编号
     * @return 订单数量
     */
    Long getOrderCountByPriceAgreementId(Long priceAgreementId);

    /**
     * 获得指定状态的订单数量
     *
     * @param statuses 状态数组
     * @return 订单数量
     */
    Long getOrderCountByStatuses(Collection<Integer> statuses);

    /**
     * 获得指定日期受理的订单数量，不含待受理、已取消的订单
     *
     * @param beginTime 当天的开始时间
     * @return 订单数量
     */
    Long getAcceptedOrderCountByAcceptTime(LocalDateTime beginTime);

    /**
     * 获得毛利统计的订单分页，不含待受理、已取消的订单
     *
     * @param pageParam 分页参数
     * @param keyword 订单号或货主名称，可为空
     * @param startTime 创建时间下限，可为空
     * @param endTime 创建时间上限，可为空
     * @return 订单分页
     */
    PageResult<TmsOrderDO> getProfitOrderPage(PageParam pageParam, String keyword, LocalDateTime startTime,
                                              LocalDateTime endTime);

    /**
     * 获得毛利统计的订单列表，不含待受理、已取消的订单
     *
     * @param startTime 创建时间下限，可为空
     * @param endTime 创建时间上限，可为空
     * @param customerIds 货主编号数组，可为空
     * @return 订单列表
     */
    List<TmsOrderDO> getProfitOrderList(LocalDateTime startTime, LocalDateTime endTime, Collection<Long> customerIds);

}
