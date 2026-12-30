package cn.iocoder.yudao.module.tms.service.order.agreement;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementItemDO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.List;

/**
 * TMS 价格协议 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsPriceAgreementService {

    /**
     * 创建价格协议
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPriceAgreement(@Valid TmsPriceAgreementSaveReqVO createReqVO);

    /**
     * 更新价格协议，只支持已停用、未被使用的协议
     *
     * @param updateReqVO 更新信息
     */
    void updatePriceAgreement(@Valid TmsPriceAgreementSaveReqVO updateReqVO);

    /**
     * 更新价格协议状态；调价时，停用旧协议并新建协议
     *
     * @param id 编号
     * @param status 状态
     */
    void updatePriceAgreementStatus(Long id, Integer status);

    /**
     * 删除价格协议，只支持已停用、未被使用的协议
     *
     * @param id 编号
     */
    void deletePriceAgreement(Long id);

    /**
     * 获得价格协议
     *
     * @param id 编号
     * @return 价格协议
     */
    TmsPriceAgreementDO getPriceAgreement(Long id);

    /**
     * 获得价格协议分页
     *
     * @param pageReqVO 分页查询
     * @return 价格协议分页
     */
    PageResult<TmsPriceAgreementDO> getPriceAgreementPage(TmsPriceAgreementPageReqVO pageReqVO);

    /**
     * 获得价格协议明细列表
     *
     * @param agreementId 协议编号
     * @return 明细列表
     */
    List<TmsPriceAgreementItemDO> getPriceAgreementItemList(Long agreementId);

    /**
     * 获得往来对象的协议数量
     *
     * @param direction 协议方向
     * @param partnerId 往来对象编号
     * @return 协议数量
     */
    Long getPriceAgreementCount(Integer direction, Long partnerId);

    /**
     * 价格试算，没有匹配的协议、线路时报错
     *
     * @param reqVO 试算信息
     * @return 试算结果
     */
    TmsPriceCalculateRespVO calculatePrice(@Valid TmsPriceCalculateReqVO reqVO);

    /**
     * 按指定协议试算，用于沿用派车、下单时的协议快照
     *
     * @param agreementId 协议编号
     * @param reqVO 试算信息
     * @return 试算结果，没有匹配时返回 null
     */
    TmsPriceCalculateRespVO calculatePriceByAgreementId(Long agreementId, TmsPriceCalculateReqVO reqVO);

    /**
     * 按派车单试算应付，只支持外协车次
     *
     * @param tripId 派车单编号
     * @return 试算结果
     */
    TmsPriceCalculateRespVO calculatePriceByTripId(Long tripId);

    /**
     * 构建派车单的应付试算信息
     *
     * @param trip 派车单
     * @return 试算信息
     */
    TmsPriceCalculateReqVO buildTripCalculateReqVO(TmsTripDO trip);

    /**
     * 校验派车单的应付协议
     *
     * @param agreementId 协议编号
     * @param carrierId 承运商编号
     * @param date 计划发车日期
     */
    void validateTripAgreement(Long agreementId, Long carrierId, LocalDate date);

    /**
     * 按配载和站序构建试算条件
     *
     * @param trip 派车单
     * @param stops 经停站
     * @param tripOrders 配载明细
     * @return 试算条件
     */
    TmsPriceCalculateReqVO buildTripCalculateReqVO(TmsTripDO trip, List<TmsTripStopDO> stops,
                                                   List<TmsTripOrderDO> tripOrders);

}
