package cn.iocoder.yudao.module.tms.service.finance.payment;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentVoidReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 收付款 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsPaymentService {

    /**
     * 创建收付款单，并核销对账单；核销金额合计需要等于收付金额
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPayment(@Valid TmsPaymentCreateReqVO createReqVO);

    /**
     * 作废收付款单，并回滚全部核销
     *
     * @param reqVO 作废信息
     * @param userId 作废人
     */
    void voidPayment(@Valid TmsPaymentVoidReqVO reqVO, Long userId);

    /**
     * 获得收付款单
     *
     * @param id 编号
     * @return 收付款单
     */
    TmsPaymentDO getPayment(Long id);

    /**
     * 获得收付款单分页
     *
     * @param pageReqVO 分页查询
     * @return 收付款单分页
     */
    PageResult<TmsPaymentDO> getPaymentPage(TmsPaymentPageReqVO pageReqVO);

    /**
     * 获得收付款单列表
     *
     * @param ids 编号数组
     * @return 收付款单列表
     */
    List<TmsPaymentDO> getPaymentList(Collection<Long> ids);

    /**
     * 获得收付款单 Map
     *
     * @param ids 编号数组
     * @return 收付款单 Map，key 为编号
     */
    default Map<Long, TmsPaymentDO> getPaymentMap(Collection<Long> ids) {
        return convertMap(getPaymentList(ids), TmsPaymentDO::getId);
    }

    /**
     * 获得收付款单的核销明细列表
     *
     * @param paymentId 收付款单编号
     * @return 核销明细列表
     */
    List<TmsPaymentItemDO> getPaymentItemList(Long paymentId);

    /**
     * 获得多个收付款单的核销明细列表
     *
     * @param paymentIds 收付款单编号数组
     * @return 核销明细列表
     */
    List<TmsPaymentItemDO> getPaymentItemListByPaymentIds(Collection<Long> paymentIds);

    /**
     * 获得收付款单的核销明细 Map
     *
     * @param paymentIds 收付款单编号数组
     * @return 核销明细 Map，key 为收付款单编号
     */
    default Map<Long, List<TmsPaymentItemDO>> getPaymentItemMapByPaymentIds(Collection<Long> paymentIds) {
        return convertMultiMap(getPaymentItemListByPaymentIds(paymentIds), TmsPaymentItemDO::getPaymentId);
    }

    /**
     * 获得对账单的核销明细列表
     *
     * @param statementId 对账单编号
     * @return 核销明细列表
     */
    List<TmsPaymentItemDO> getPaymentItemListByStatementId(Long statementId);

}
