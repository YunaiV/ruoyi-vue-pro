package cn.iocoder.yudao.module.tms.service.dispatch.trip;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripReassignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateLoadedReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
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
 * TMS 派车单 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsTripService {

    /**
     * 按订单生成经停站：先装后卸，同类型、同地址合并
     *
     * @param orderIds 订单编号数组
     * @return 经停站列表
     */
    List<TmsTripCreateReqVO.Stop> generateTripStops(Collection<Long> orderIds);

    /**
     * 校验派车信息，不落库
     *
     * @param reqVO 派车信息
     * @return 禁派原因、需要确认的提醒
     */
    TmsDispatchCheckRespVO checkTrip(@Valid TmsTripCreateReqVO reqVO);

    /**
     * 创建派车单
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createTrip(@Valid TmsTripCreateReqVO createReqVO);

    /**
     * 更新待发车派车单的配载
     *
     * @param updateReqVO 更新信息
     */
    void updateTrip(@Valid TmsTripUpdateReqVO updateReqVO);

    /**
     * 改派车辆、司机
     *
     * @param reqVO 改派信息
     */
    void reassignTrip(@Valid TmsTripReassignReqVO reqVO);

    /**
     * 修正实装量
     *
     * @param reqVO 实装量
     */
    void updateTripLoaded(@Valid TmsTripUpdateLoadedReqVO reqVO);

    /**
     * 作废派车单，释放订单的已派量
     *
     * @param reqVO 作废信息
     */
    void cancelTrip(@Valid TmsTripCancelReqVO reqVO);

    /**
     * 锁定派车单，不存在时报错
     *
     * @param id 编号
     * @return 派车单
     */
    TmsTripDO lockTrip(Long id);

    /**
     * 校验派车单存在
     *
     * @param id 编号
     * @return 派车单
     */
    TmsTripDO validateTripExists(Long id);

    /**
     * 获得派车单
     *
     * @param id 编号
     * @return 派车单
     */
    TmsTripDO getTrip(Long id);

    /**
     * 获得派车单分页
     *
     * @param pageReqVO 分页查询
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getTripPage(TmsTripPageReqVO pageReqVO);

    /**
     * 获得司机的派车单分页
     *
     * @param pageParam 分页参数
     * @param driverId 司机编号
     * @param statuses 状态数组
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getTripPageByDriverId(PageParam pageParam, Long driverId, Collection<Integer> statuses);

    /**
     * 获得在途跟踪的派车单分页
     *
     * @param pageReqVO 分页查询
     * @param delayedTime 停滞判断时间，最新节点早于该时间视为停滞
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getTrackTripPage(TmsTrackTripPageReqVO pageReqVO, LocalDateTime delayedTime);

    /**
     * 获得毛利统计的派车单分页，不含已作废的派车单
     *
     * @param pageParam 分页参数
     * @param no 派车单号，可为空
     * @param startTime 创建时间下限，可为空
     * @param endTime 创建时间上限，可为空
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getProfitTripPage(PageParam pageParam, String no, LocalDateTime startTime,
                                            LocalDateTime endTime);

    /**
     * 获得派车单列表
     *
     * @param ids 编号数组
     * @return 派车单列表
     */
    List<TmsTripDO> getTripList(Collection<Long> ids);

    /**
     * 获得派车单 Map
     *
     * @param ids 编号数组
     * @return 派车单 Map，key 为编号
     */
    default Map<Long, TmsTripDO> getTripMap(Collection<Long> ids) {
        return convertMap(getTripList(ids), TmsTripDO::getId);
    }

    /**
     * 按派车单号模糊查询编号，用于其它单据按派车单号搜索
     *
     * @param no 派车单号
     * @return 派车单编号集合；派车单号为空时返回 null
     */
    Set<Long> getTripIdsByNo(String no);

    /**
     * 校验经停站存在
     *
     * @param id 编号
     * @return 经停站
     */
    TmsTripStopDO validateTripStopExists(Long id);

    /**
     * 获得经停站列表，按站点顺序升序
     *
     * @param tripIds 派车单编号数组
     * @return 经停站列表
     */
    List<TmsTripStopDO> getTripStopListByTripIds(Collection<Long> tripIds);

    /**
     * 获得经停站 Map
     *
     * @param tripIds 派车单编号数组
     * @return 经停站 Map，key 为派车单编号，值按站点顺序升序
     */
    default Map<Long, List<TmsTripStopDO>> getTripStopMapByTripIds(Collection<Long> tripIds) {
        return convertMultiMap(getTripStopListByTripIds(tripIds), TmsTripStopDO::getTripId);
    }

    /**
     * 获得派车单的配载列表
     *
     * @param tripIds 派车单编号数组
     * @return 配载列表
     */
    List<TmsTripOrderDO> getTripOrderListByTripIds(Collection<Long> tripIds);

    /**
     * 获得派车单的配载 Map
     *
     * @param tripIds 派车单编号数组
     * @return 配载 Map，key 为派车单编号
     */
    default Map<Long, List<TmsTripOrderDO>> getTripOrderMapByTripIds(Collection<Long> tripIds) {
        return convertMultiMap(getTripOrderListByTripIds(tripIds), TmsTripOrderDO::getTripId);
    }

    /**
     * 获得订单的配载列表，包含已作废的派车单
     *
     * @param orderIds 订单编号数组
     * @return 配载列表
     */
    List<TmsTripOrderDO> getTripOrderListByOrderIds(Collection<Long> orderIds);

    /**
     * 获得订单的有效配载列表，不包含已作废的派车单
     *
     * @param orderIds 订单编号数组
     * @return 配载列表
     */
    List<TmsTripOrderDO> getActiveTripOrderListByOrderIds(Collection<Long> orderIds);

    /**
     * 校验订单在派车单中
     *
     * @param tripId 派车单编号
     * @param orderId 订单编号
     * @return 配载
     */
    TmsTripOrderDO validateTripOrderExists(Long tripId, Long orderId);

    /**
     * 获得指定状态的派车单数量
     *
     * @param status 状态
     * @return 派车单数量
     */
    Long getTripCountByStatus(Integer status);

    /**
     * 获得承运商的派车单数量
     *
     * @param carrierId 承运商编号
     * @return 派车单数量
     */
    Long getTripCountByCarrierId(Long carrierId);

    /**
     * 获得车辆的派车单数量，包含作为主车、挂车
     *
     * @param vehicleId 车辆编号
     * @return 派车单数量
     */
    Long getTripCountByVehicleId(Long vehicleId);

    /**
     * 获得司机的派车单数量
     *
     * @param driverId 司机编号
     * @return 派车单数量
     */
    Long getTripCountByDriverId(Long driverId);

    /**
     * 获得车辆运输中的派车单列表
     *
     * @param vehicleIds 车辆编号数组
     * @return 派车单列表
     */
    List<TmsTripDO> getRunningTripListByVehicleIds(Collection<Long> vehicleIds);

    /**
     * 获得司机运输中的派车单列表
     *
     * @param driverId 司机编号
     * @return 派车单列表
     */
    List<TmsTripDO> getRunningTripListByDriverId(Long driverId);

    /**
     * 校验主车、挂车、司机没有其它运输中的派车单
     *
     * @param trip 派车单
     */
    void validateTripCapacityNotRunning(TmsTripDO trip);

    /**
     * 获得司机近期的派车单列表：运输中，或在指定时间后完成
     *
     * @param driverId 司机编号
     * @param finishTime 完成时间下限
     * @return 派车单列表
     */
    List<TmsTripDO> getRecentTripListByDriverId(Long driverId, LocalDateTime finishTime);

    /**
     * 修正订单的实装量，并同步订单已派量
     *
     * @param order 订单
     * @param oldTripOrder 原配载
     * @param loadedTripOrder 新实装量
     */
    void updateTripOrderLoaded(TmsOrderDO order, TmsTripOrderDO oldTripOrder, TmsTripOrderDO loadedTripOrder);

    /**
     * 更新派车单为运输中，仅由发车调用
     *
     * @param id 编号
     * @param departTime 发车时间
     */
    void updateTripDeparted(Long id, LocalDateTime departTime);

    /**
     * 更新派车单为已完成，仅由全部站点完成时调用
     *
     * @param id 编号
     * @param finishTime 完成时间
     */
    void updateTripFinished(Long id, LocalDateTime finishTime);

    /**
     * 更新派车单的应付价格协议
     *
     * @param id 编号
     * @param priceAgreementId 价格协议编号
     */
    void updateTripPriceAgreementId(Long id, Long priceAgreementId);

    /**
     * 按原状态更新经停站，防止重复打卡
     *
     * @param id 经停站编号
     * @param status 原状态
     * @param updateObj 更新内容
     * @return 更新行数
     */
    int updateTripStopByIdAndStatus(Long id, Integer status, TmsTripStopDO updateObj);

    /**
     * 更新配载的实卸主计量
     *
     * @param id 配载编号
     * @param unloadedMeasure 实卸主计量
     */
    void updateTripOrderUnloadedMeasure(Long id, BigDecimal unloadedMeasure);

    /**
     * 按派车方案试算干线应付
     *
     * @param reqVO 派车信息
     * @return 试算结果
     */
    TmsPriceCalculateRespVO calculateTripPrice(@Valid TmsTripCreateReqVO reqVO);

    /**
     * 获得使用价格协议的派车单数量
     *
     * @param priceAgreementId 价格协议编号
     * @return 派车单数量
     */
    Long getTripCountByPriceAgreementId(Long priceAgreementId);

}
