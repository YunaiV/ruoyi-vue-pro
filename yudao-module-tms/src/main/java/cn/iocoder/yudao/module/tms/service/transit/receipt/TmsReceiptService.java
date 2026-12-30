package cn.iocoder.yudao.module.tms.service.transit.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptCancelConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptRejectReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 回单 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsReceiptService {

    /**
     * 判断回单是否已放行：已核收或豁免放行
     *
     * @param receipt 回单，可为空
     * @return 是否已放行
     */
    static boolean isPassed(TmsReceiptDO receipt) {
        return receipt != null && ObjectUtils.equalsAny(receipt.getStatus(),
                TmsReceiptStatusEnum.AUDITED.getStatus(), TmsReceiptStatusEnum.EXEMPTED.getStatus());
    }

    /**
     * 建立回单，仅由签收调用；资料齐全时进入待核收，否则待上传
     *
     * @param receipt 回单
     * @param order 订单
     * @return 编号
     */
    Long createReceipt(TmsReceiptDO receipt, TmsOrderDO order);

    /**
     * 上传回单，只支持待上传、已驳回
     *
     * @param reqVO 回单信息
     */
    void uploadReceipt(@Valid TmsReceiptUploadReqVO reqVO);

    /**
     * 司机上传回单，大宗同时上传磅单；与已有内容合并
     *
     * @param updateObj 回单，只包含编号和本次提交的内容
     */
    void uploadReceiptByDriver(TmsReceiptDO updateObj);

    /**
     * 核收回单；大宗按实收净重生成应收，并校准未入账的干线应付
     *
     * @param reqVO 核收信息
     * @param userId 审核人
     */
    void confirmReceipt(@Valid TmsReceiptConfirmReqVO reqVO, Long userId);

    /**
     * 驳回回单
     *
     * @param reqVO 驳回信息
     * @param userId 审核人
     */
    void rejectReceipt(@Valid TmsReceiptRejectReqVO reqVO, Long userId);

    /**
     * 反核收回单，关联费用已入账时报错
     *
     * @param reqVO 反核收信息
     */
    void cancelConfirmReceipt(@Valid TmsReceiptCancelConfirmReqVO reqVO);

    /**
     * 全损时豁免放行；订单尚未签收时，直接建立豁免的回单，不生成大宗应收
     *
     * @param orderId 订单编号
     * @param tripId 派车单编号
     * @param remark 说明
     * @param userId 审核人
     */
    void exemptReceiptByTotalLoss(Long orderId, Long tripId, String remark, Long userId);

    /**
     * 判断回单资料是否齐全：大宗还需要磅单照片、装货净重、实收净重
     *
     * @param receipt 回单
     * @param bulk 是否大宗
     * @return 是否齐全
     */
    boolean isReceiptComplete(TmsReceiptDO receipt, boolean bulk);

    /**
     * 校验回单存在
     *
     * @param id 编号
     * @return 回单
     */
    TmsReceiptDO validateReceiptExists(Long id);

    /**
     * 校验回单存在
     *
     * @param orderId 订单编号
     * @param tripId 派车单编号
     * @return 回单
     */
    TmsReceiptDO validateReceiptExists(Long orderId, Long tripId);

    /**
     * 获得回单
     *
     * @param id 编号
     * @return 回单
     */
    TmsReceiptDO getReceipt(Long id);

    /**
     * 获得回单
     *
     * @param orderId 订单编号
     * @param tripId 派车单编号
     * @return 回单
     */
    TmsReceiptDO getReceipt(Long orderId, Long tripId);

    /**
     * 获得回单分页
     *
     * @param pageReqVO 分页查询
     * @return 回单分页
     */
    PageResult<TmsReceiptDO> getReceiptPage(TmsReceiptPageReqVO pageReqVO);

    /**
     * 获得订单的回单列表
     *
     * @param orderIds 订单编号数组
     * @return 回单列表
     */
    List<TmsReceiptDO> getReceiptListByOrderIds(Collection<Long> orderIds);

    /**
     * 获得订单的回单 Map
     *
     * @param orderIds 订单编号数组
     * @return 回单 Map，key 为订单编号
     */
    default Map<Long, List<TmsReceiptDO>> getReceiptMapByOrderIds(Collection<Long> orderIds) {
        return convertMultiMap(getReceiptListByOrderIds(orderIds), TmsReceiptDO::getOrderId);
    }

    /**
     * 获得派车单的回单列表
     *
     * @param tripId 派车单编号
     * @return 回单列表
     */
    List<TmsReceiptDO> getReceiptListByTripId(Long tripId);

    /**
     * 获得指定状态的回单数量
     *
     * @param status 状态
     * @return 回单数量
     */
    Long getReceiptCountByStatus(Integer status);

    /**
     * 获得回单未放行的费用，这些费用不能进入对账单
     *
     * @param fees 费用列表
     * @return 费用编号集合
     */
    Set<Long> getBlockedFeeIds(Collection<TmsFeeDO> fees);

    /**
     * 获得受控费用已入账的回单
     *
     * @param receipts 回单列表
     * @return 回单编号集合
     */
    Set<Long> getBilledReceiptIds(Collection<TmsReceiptDO> receipts);

}
