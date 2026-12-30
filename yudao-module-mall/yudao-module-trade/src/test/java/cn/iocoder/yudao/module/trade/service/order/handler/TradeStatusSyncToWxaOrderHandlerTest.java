package cn.iocoder.yudao.module.trade.service.order.handler;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.pay.api.order.PayOrderApi;
import cn.iocoder.yudao.module.pay.api.order.dto.PayOrderRespDTO;
import cn.iocoder.yudao.module.pay.enums.PayChannelEnum;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.dto.SocialWxaOrderNotifyConfirmReceiveReqDTO;
import cn.iocoder.yudao.module.system.api.social.dto.SocialWxaOrderUploadShippingInfoReqDTO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.order.TradeOrderDO;
import cn.iocoder.yudao.module.trade.enums.delivery.DeliveryTypeEnum;
import cn.iocoder.yudao.module.trade.service.delivery.DeliveryExpressService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link TradeStatusSyncToWxaOrderHandler} 的单元测试类
 *
 * @author 芋道源码
 */
public class TradeStatusSyncToWxaOrderHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private TradeStatusSyncToWxaOrderHandler handler;

    @Mock
    private PayOrderApi payOrderApi;
    @Mock
    private SocialClientApi socialClientApi;
    @Mock
    private DeliveryExpressService expressService;

    @Test
    public void testAfterDeliveryOrder_express() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.EXPRESS, "SF100");
        // mock 方法
        mockPayOrder();
        when(expressService.getDeliveryExpress(eq(20L))).thenReturn(new DeliveryExpressDO().setCode("SF"));

        // 调用
        handler.afterDeliveryOrder(order);
        // 断言：只上传发货信息，不通知收货
        verify(socialClientApi).uploadWxaOrderShippingInfo(eq(UserTypeEnum.MEMBER.getValue()), argThat(reqDTO ->
                SocialWxaOrderUploadShippingInfoReqDTO.LOGISTICS_TYPE_EXPRESS.equals(reqDTO.getLogisticsType())
                        && "SF".equals(reqDTO.getExpressCompany()) && "SF100".equals(reqDTO.getLogisticsNo())));
        verifyNoMoreInteractions(socialClientApi);
    }

    @Test
    public void testAfterDeliveryOrder_blankLogisticsNo() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.EXPRESS, " ");
        // mock 方法
        mockPayOrder();

        // 调用
        handler.afterDeliveryOrder(order);
        // 断言：空白物流单号不算物流快递，按虚拟商品上传
        verify(socialClientApi).uploadWxaOrderShippingInfo(eq(UserTypeEnum.MEMBER.getValue()), argThat(reqDTO ->
                SocialWxaOrderUploadShippingInfoReqDTO.LOGISTICS_TYPE_VIRTUAL.equals(reqDTO.getLogisticsType())
                        && reqDTO.getLogisticsNo() == null));
        verifyNoMoreInteractions(socialClientApi);
    }

    @Test
    public void testAfterReceiveOrder_express() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.EXPRESS, "SF100");
        // mock 方法
        mockPayOrder();

        // 调用
        handler.afterReceiveOrder(order);
        // 断言：只通知收货，不重复上传发货信息
        verify(socialClientApi).notifyWxaOrderConfirmReceive(eq(UserTypeEnum.MEMBER.getValue()),
                eq(new SocialWxaOrderNotifyConfirmReceiveReqDTO().setTransactionId("wx100")
                        .setReceivedTime(order.getReceiveTime())));
        verifyNoMoreInteractions(socialClientApi);
    }

    @Test
    public void testAfterReceiveOrder_expressWithoutLogistics() {
        // 准备参数（快递订单，发货时选择“无需发货”）
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.EXPRESS, "");

        // 调用
        handler.afterReceiveOrder(order);
        // 断言
        verifyNoInteractions(socialClientApi);
    }

    @Test
    public void testAfterReceiveOrder_blankLogisticsNo() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.EXPRESS, " ");

        // 调用
        handler.afterReceiveOrder(order);
        // 断言：空白物流单号不算物流快递，不通知收货
        verifyNoInteractions(socialClientApi);
    }

    @Test
    public void testAfterReceiveOrder_pickUp() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_LITE, DeliveryTypeEnum.PICK_UP, null);
        // mock 方法
        mockPayOrder();

        // 调用
        handler.afterReceiveOrder(order);
        // 断言：自提没有发货阶段，核销时上传发货信息，不通知收货
        verify(socialClientApi).uploadWxaOrderShippingInfo(eq(UserTypeEnum.MEMBER.getValue()), argThat(reqDTO ->
                SocialWxaOrderUploadShippingInfoReqDTO.LOGISTICS_TYPE_PICK_UP.equals(reqDTO.getLogisticsType())
                        && "wx100".equals(reqDTO.getTransactionId())));
        verifyNoMoreInteractions(socialClientApi);
    }

    @Test
    public void testAfterReceiveOrder_notWxLite() {
        // 准备参数
        TradeOrderDO order = buildOrder(PayChannelEnum.WX_PUB, DeliveryTypeEnum.EXPRESS, "SF100");

        // 调用
        handler.afterReceiveOrder(order);
        // 断言
        verifyNoInteractions(payOrderApi, socialClientApi);
    }

    private void mockPayOrder() {
        when(payOrderApi.getOrder(eq(10L))).thenReturn(new PayOrderRespDTO().setChannelOrderNo("wx100"));
    }

    private static TradeOrderDO buildOrder(PayChannelEnum payChannel, DeliveryTypeEnum deliveryType, String logisticsNo) {
        return new TradeOrderDO().setId(1L).setPayOrderId(10L).setPayChannelCode(payChannel.getCode())
                .setDeliveryType(deliveryType.getType()).setLogisticsId(20L).setLogisticsNo(logisticsNo)
                .setReceiveTime(LocalDateTime.of(2026, 12, 24, 12, 0));
    }

}
