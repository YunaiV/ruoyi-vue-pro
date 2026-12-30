package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * 货主端托运订单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ShipperPortalOrderServiceImpl implements ShipperPortalOrderService {

    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    private TmsCustomerAddressService customerAddressService;
    @Resource
    private TmsOrderService orderService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(ShipperPortalOrderSaveReqVO createReqVO, Long userId) {
        // 1.1 校验当前货主
        Long customerId = getCustomerId(userId);
        // 1.2 校验常用发货地址
        TmsCustomerAddressDO senderAddress = validateOrderAddress(createReqVO.getSenderAddressId(), customerId);
        // 1.3 校验常用收货地址
        TmsCustomerAddressDO receiverAddress = validateOrderAddress(createReqVO.getReceiverAddressId(), customerId);

        // 2. 创建订单
        TmsOrderSaveReqVO orderReqVO = convertOrder(createReqVO, customerId);
        fillOrderAddress(orderReqVO, senderAddress, receiverAddress);
        return orderService.createOrder(orderReqVO, TmsOrderSourceTypeEnum.SHIPPER);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrder(ShipperPortalOrderSaveReqVO updateReqVO, Long userId) {
        // 1.1 校验订单属于当前货主
        TmsOrderDO order = getOrder(updateReqVO.getId(), userId);
        // 1.2 校验常用发货地址
        TmsCustomerAddressDO senderAddress = validateOrderAddress(updateReqVO.getSenderAddressId(),
                order.getCustomerId());
        // 1.3 校验常用收货地址
        TmsCustomerAddressDO receiverAddress = validateOrderAddress(updateReqVO.getReceiverAddressId(),
                order.getCustomerId());

        // 2. 更新订单
        TmsOrderSaveReqVO orderReqVO = convertOrder(updateReqVO, order.getCustomerId());
        fillOrderAddress(orderReqVO, senderAddress, receiverAddress);
        orderService.updateShipperOrder(orderReqVO);
    }

    @VisibleForTesting
    TmsCustomerAddressDO validateOrderAddress(Long addressId, Long customerId) {
        return addressId != null ? customerAddressService.validateCustomerAddress(addressId, customerId) : null;
    }

    private Long getCustomerId(Long userId) {
        return partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.CUSTOMER.getType()).getPartyId();
    }

    /**
     * 将货主端订单信息，转换为订单保存信息
     *
     * @param reqVO 货主端订单信息
     * @param customerId 货主编号
     * @return 订单保存信息
     */
    private TmsOrderSaveReqVO convertOrder(ShipperPortalOrderSaveReqVO reqVO, Long customerId) {
        // 1. 转换订单；货主、来源由服务端确定，不接收状态和运费
        TmsOrderSaveReqVO order = BeanUtils.toBean(reqVO, TmsOrderSaveReqVO.class).setCustomerId(customerId)
                .setSourceNo(reqVO.getCustomerOrderNo())
                .setTransportMode(ObjUtil.defaultIfNull(reqVO.getTransportMode(), TmsTransportModeEnum.FTL.getMode()));
        // 2. 主计量依次取有值的重量、体积、件数
        List<ShipperPortalOrderSaveReqVO.Goods> goods = reqVO.getGoods();
        if (sumBigDecimal(goods, ShipperPortalOrderSaveReqVO.Goods::getWeight).signum() > 0
                || TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())) {
            order.setMeasureType(TmsMeasureTypeEnum.WEIGHT.getType());
        } else if (sumBigDecimal(goods, ShipperPortalOrderSaveReqVO.Goods::getVolume).signum() > 0) {
            order.setMeasureType(TmsMeasureTypeEnum.VOLUME.getType());
        } else {
            order.setMeasureType(TmsMeasureTypeEnum.COUNT.getType());
        }
        // 3. 声明货值按整单填写，记录在首条明细
        order.setItems(BeanUtils.toBean(goods, TmsOrderSaveReqVO.Item.class));
        order.getItems().get(0).setAmount(reqVO.getDeclaredValue());
        return order;
    }

    /**
     * 填充收发货地址：选择常用地址时，使用常用地址覆盖
     *
     * @param order 订单保存信息
     * @param senderAddress 常用发货地址，可为空
     * @param receiverAddress 常用收货地址，可为空
     */
    private void fillOrderAddress(TmsOrderSaveReqVO order, TmsCustomerAddressDO senderAddress,
                                  TmsCustomerAddressDO receiverAddress) {
        if (senderAddress != null) {
            order.setSenderName(StrUtil.emptyToDefault(senderAddress.getSiteName(), senderAddress.getContactName()))
                    .setSenderContact(senderAddress.getContactName()).setSenderMobile(senderAddress.getContactMobile())
                    .setSenderAreaId(senderAddress.getAreaId()).setSenderAddress(senderAddress.getAddress());
        }
        if (receiverAddress != null) {
            order.setReceiverName(StrUtil.emptyToDefault(receiverAddress.getSiteName(),
                            receiverAddress.getContactName()))
                    .setReceiverContact(receiverAddress.getContactName())
                    .setReceiverMobile(receiverAddress.getContactMobile())
                    .setReceiverAreaId(receiverAddress.getAreaId()).setReceiverAddress(receiverAddress.getAddress());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(ShipperPortalOrderCancelReqVO reqVO, Long userId) {
        // 1. 校验订单属于当前货主
        getOrder(reqVO.getId(), userId);
        // 2. 取消订单
        orderService.cancelShipperOrder(reqVO.getId(), reqVO.getReason());
    }

    @Override
    public TmsOrderDO getOrder(Long id, Long userId) {
        Long customerId = getCustomerId(userId);
        TmsOrderDO order = id != null ? orderService.getOrder(id) : null;
        if (order == null || ObjUtil.notEqual(order.getCustomerId(), customerId)) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return order;
    }

    @Override
    public PageResult<TmsOrderDO> getOrderPage(ShipperPortalOrderPageReqVO pageReqVO, Long userId) {
        return orderService.getPortalOrderPage(pageReqVO, getCustomerId(userId), pageReqVO.getKeyword(),
                pageReqVO.getConsigneeName(), pageReqVO.getCreateTime(), pageReqVO.getStatuses());
    }

    @Override
    public List<TmsCustomerAddressDO> getAddressList(Long userId) {
        return customerAddressService.getCustomerAddressList(getCustomerId(userId));
    }

}
