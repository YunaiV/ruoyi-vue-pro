package cn.iocoder.yudao.module.wms.service.order.shipment;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.shipment.vo.detail.WmsShipmentOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.shipment.vo.order.WmsShipmentOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.shipment.WmsShipmentOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.shipment.WmsShipmentOrderDetailMapper;
import cn.iocoder.yudao.module.wms.service.md.item.WmsItemSkuService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.SHIPMENT_ORDER_DETAIL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link WmsShipmentOrderDetailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsShipmentOrderDetailServiceImpl.class)
public class WmsShipmentOrderDetailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsShipmentOrderDetailServiceImpl shipmentOrderDetailService;

    @Resource
    private WmsShipmentOrderDetailMapper shipmentOrderDetailMapper;

    @MockBean
    private WmsItemSkuService itemSkuService;

    @Test
    public void testCreateShipmentOrderDetailList_success() {
        // 准备参数
        Long orderId = 10L;
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderReqVO(
                createShipmentOrderDetailReqVO(null, 1001L, "1.00"),
                createShipmentOrderDetailReqVO(null, 1002L, "2.00"));

        // 调用
        shipmentOrderDetailService.createShipmentOrderDetailList(orderId, reqVO);
        // 断言：查询不带排序，按 SKU 取明细
        Map<Long, WmsShipmentOrderDetailDO> detailMap = convertMap(
                shipmentOrderDetailMapper.selectListByOrderId(orderId), WmsShipmentOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(orderId, detailMap.get(1001L).getOrderId());
        assertEquals(orderId, detailMap.get(1002L).getOrderId());
        assertEquals(100L, detailMap.get(1001L).getWarehouseId());
        assertEquals(0, new BigDecimal("100.00").compareTo(detailMap.get(1001L).getTotalPrice()));
        assertEquals(0, new BigDecimal("200.00").compareTo(detailMap.get(1002L).getTotalPrice()));
    }

    @Test
    public void testCreateShipmentOrderDetailList_ignoreId() {
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderReqVO(
                createShipmentOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用
        shipmentOrderDetailService.createShipmentOrderDetailList(10L, reqVO);
        // 断言：传入的编号不被采用，由数据库重新分配
        List<WmsShipmentOrderDetailDO> details = shipmentOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertNotNull(details.get(0).getId());
        assertNotEquals(999L, details.get(0).getId());
        assertEquals(1001L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateShipmentOrderDetailList_diff() {
        // mock 数据
        Long orderId = 10L;
        WmsShipmentOrderDetailDO detail01 = createShipmentOrderDetail(orderId, 1001L, "1.00");
        WmsShipmentOrderDetailDO detail02 = createShipmentOrderDetail(orderId, 1002L, "2.00");
        shipmentOrderDetailMapper.insert(detail01);
        shipmentOrderDetailMapper.insert(detail02);
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderReqVO(
                createShipmentOrderDetailReqVO(detail01.getId(), 2001L, "11.00"),
                createShipmentOrderDetailReqVO(null, 2002L, "22.00"));

        // 调用
        shipmentOrderDetailService.updateShipmentOrderDetailList(orderId, reqVO);
        // 断言：修改
        WmsShipmentOrderDetailDO dbUpdateDetail = shipmentOrderDetailMapper.selectById(detail01.getId());
        assertNotNull(dbUpdateDetail);
        assertEquals(orderId, dbUpdateDetail.getOrderId());
        assertEquals(2001L, dbUpdateDetail.getSkuId());
        assertEquals(0, new BigDecimal("11.00").compareTo(dbUpdateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("1100.00").compareTo(dbUpdateDetail.getTotalPrice()));
        // 断言：新增
        List<WmsShipmentOrderDetailDO> details = shipmentOrderDetailMapper.selectListByOrderId(orderId);
        assertEquals(2, details.size());
        WmsShipmentOrderDetailDO dbCreateDetail = details.stream()
                .filter(detail -> Long.valueOf(2002L).equals(detail.getSkuId()))
                .findFirst().orElse(null);
        assertNotNull(dbCreateDetail);
        assertEquals(orderId, dbCreateDetail.getOrderId());
        assertEquals(0, new BigDecimal("22.00").compareTo(dbCreateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("2200.00").compareTo(dbCreateDetail.getTotalPrice()));
        // 断言：删除
        assertNull(shipmentOrderDetailMapper.selectById(detail02.getId()));
    }

    @Test
    public void testUpdateShipmentOrderDetailList_detailNotExists() {
        // mock 数据（同一张出库单已有的明细）
        WmsShipmentOrderDetailDO oldDetail = createShipmentOrderDetail(10L, 1002L, "2.00");
        shipmentOrderDetailMapper.insert(oldDetail);
        // 准备参数
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderReqVO(
                createShipmentOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderDetailService.updateShipmentOrderDetailList(10L, reqVO),
                SHIPMENT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：原明细未被删除，也没有新增明细
        List<WmsShipmentOrderDetailDO> details = shipmentOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertEquals(oldDetail.getId(), details.get(0).getId());
        assertEquals(1002L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateShipmentOrderDetailList_detailOfOtherOrder() {
        // mock 数据（另一张出库单的明细）
        WmsShipmentOrderDetailDO otherDetail = createShipmentOrderDetail(20L, 1001L, "1.00");
        shipmentOrderDetailMapper.insert(otherDetail);
        // 准备参数：更新出库单 10 的明细，却带了出库单 20 的明细编号
        WmsShipmentOrderSaveReqVO reqVO = createShipmentOrderReqVO(
                createShipmentOrderDetailReqVO(otherDetail.getId(), 2001L, "11.00"));

        // 调用，并断言异常
        assertServiceException(() -> shipmentOrderDetailService.updateShipmentOrderDetailList(10L, reqVO),
                SHIPMENT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：另一张出库单的明细没有被修改
        WmsShipmentOrderDetailDO dbOtherDetail = shipmentOrderDetailMapper.selectById(otherDetail.getId());
        assertEquals(20L, dbOtherDetail.getOrderId());
        assertEquals(1001L, dbOtherDetail.getSkuId());
    }

    private static WmsShipmentOrderSaveReqVO createShipmentOrderReqVO(WmsShipmentOrderDetailSaveReqVO... details) {
        WmsShipmentOrderSaveReqVO reqVO = new WmsShipmentOrderSaveReqVO();
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setWarehouseId(100L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsShipmentOrderDetailSaveReqVO createShipmentOrderDetailReqVO(Long id, Long skuId, String quantity) {
        WmsShipmentOrderDetailSaveReqVO reqVO = new WmsShipmentOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal("100.00"));
        reqVO.setTotalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")));
        return reqVO;
    }

    private static WmsShipmentOrderDetailDO createShipmentOrderDetail(Long orderId, Long skuId, String quantity) {
        return WmsShipmentOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .warehouseId(100L)
                .quantity(new BigDecimal(quantity))
                .price(new BigDecimal("100.00"))
                .totalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")))
                .build();
    }

}
