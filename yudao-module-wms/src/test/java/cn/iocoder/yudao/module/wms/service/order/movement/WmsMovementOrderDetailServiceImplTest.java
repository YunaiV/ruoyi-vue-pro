package cn.iocoder.yudao.module.wms.service.order.movement;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.movement.vo.detail.WmsMovementOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.movement.vo.order.WmsMovementOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.movement.WmsMovementOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.movement.WmsMovementOrderDetailMapper;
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
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MOVEMENT_ORDER_DETAIL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link WmsMovementOrderDetailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsMovementOrderDetailServiceImpl.class)
public class WmsMovementOrderDetailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsMovementOrderDetailServiceImpl movementOrderDetailService;

    @Resource
    private WmsMovementOrderDetailMapper movementOrderDetailMapper;

    @MockBean
    private WmsItemSkuService itemSkuService;

    @Test
    public void testCreateMovementOrderDetailList_success() {
        // 准备参数
        Long orderId = 10L;
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(
                createMovementOrderDetailReqVO(null, 1001L, "1.00"),
                createMovementOrderDetailReqVO(null, 1002L, "2.00"));

        // 调用
        movementOrderDetailService.createMovementOrderDetailList(orderId, reqVO);
        // 断言：查询不带排序，按 SKU 取明细
        Map<Long, WmsMovementOrderDetailDO> detailMap = convertMap(
                movementOrderDetailMapper.selectListByOrderId(orderId), WmsMovementOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(orderId, detailMap.get(1001L).getOrderId());
        assertEquals(orderId, detailMap.get(1002L).getOrderId());
        assertEquals(100L, detailMap.get(1001L).getSourceWarehouseId());
        assertEquals(200L, detailMap.get(1001L).getTargetWarehouseId());
        assertEquals(0, new BigDecimal("100.00").compareTo(detailMap.get(1001L).getTotalPrice()));
        assertEquals(0, new BigDecimal("200.00").compareTo(detailMap.get(1002L).getTotalPrice()));
    }

    @Test
    public void testCreateMovementOrderDetailList_ignoreId() {
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(
                createMovementOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用
        movementOrderDetailService.createMovementOrderDetailList(10L, reqVO);
        // 断言：传入的编号不被采用，由数据库重新分配
        List<WmsMovementOrderDetailDO> details = movementOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertNotNull(details.get(0).getId());
        assertNotEquals(999L, details.get(0).getId());
        assertEquals(1001L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateMovementOrderDetailList_diff() {
        // mock 数据
        Long orderId = 10L;
        WmsMovementOrderDetailDO detail01 = createMovementOrderDetail(orderId, 1001L, "1.00");
        WmsMovementOrderDetailDO detail02 = createMovementOrderDetail(orderId, 1002L, "2.00");
        movementOrderDetailMapper.insert(detail01);
        movementOrderDetailMapper.insert(detail02);
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(
                createMovementOrderDetailReqVO(detail01.getId(), 2001L, "11.00"),
                createMovementOrderDetailReqVO(null, 2002L, "22.00"));

        // 调用
        movementOrderDetailService.updateMovementOrderDetailList(orderId, reqVO);
        // 断言：修改
        WmsMovementOrderDetailDO dbUpdateDetail = movementOrderDetailMapper.selectById(detail01.getId());
        assertNotNull(dbUpdateDetail);
        assertEquals(orderId, dbUpdateDetail.getOrderId());
        assertEquals(2001L, dbUpdateDetail.getSkuId());
        assertEquals(0, new BigDecimal("11.00").compareTo(dbUpdateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("1100.00").compareTo(dbUpdateDetail.getTotalPrice()));
        assertEquals(100L, dbUpdateDetail.getSourceWarehouseId());
        assertEquals(200L, dbUpdateDetail.getTargetWarehouseId());
        // 断言：新增
        List<WmsMovementOrderDetailDO> details = movementOrderDetailMapper.selectListByOrderId(orderId);
        assertEquals(2, details.size());
        WmsMovementOrderDetailDO dbCreateDetail = details.stream()
                .filter(detail -> Long.valueOf(2002L).equals(detail.getSkuId()))
                .findFirst().orElse(null);
        assertNotNull(dbCreateDetail);
        assertEquals(orderId, dbCreateDetail.getOrderId());
        assertEquals(0, new BigDecimal("22.00").compareTo(dbCreateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("2200.00").compareTo(dbCreateDetail.getTotalPrice()));
        // 断言：删除
        assertNull(movementOrderDetailMapper.selectById(detail02.getId()));
    }

    @Test
    public void testUpdateMovementOrderDetailList_detailNotExists() {
        // mock 数据（同一张移库单已有的明细）
        WmsMovementOrderDetailDO oldDetail = createMovementOrderDetail(10L, 1002L, "2.00");
        movementOrderDetailMapper.insert(oldDetail);
        // 准备参数
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(
                createMovementOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用，并断言异常
        assertServiceException(() -> movementOrderDetailService.updateMovementOrderDetailList(10L, reqVO),
                MOVEMENT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：原明细未被删除，也没有新增明细
        List<WmsMovementOrderDetailDO> details = movementOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertEquals(oldDetail.getId(), details.get(0).getId());
        assertEquals(1002L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateMovementOrderDetailList_detailOfOtherOrder() {
        // mock 数据（另一张移库单的明细）
        WmsMovementOrderDetailDO otherDetail = createMovementOrderDetail(20L, 1001L, "1.00");
        movementOrderDetailMapper.insert(otherDetail);
        // 准备参数：更新移库单 10 的明细，却带了移库单 20 的明细编号
        WmsMovementOrderSaveReqVO reqVO = createMovementOrderReqVO(
                createMovementOrderDetailReqVO(otherDetail.getId(), 2001L, "11.00"));

        // 调用，并断言异常
        assertServiceException(() -> movementOrderDetailService.updateMovementOrderDetailList(10L, reqVO),
                MOVEMENT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：另一张移库单的明细没有被修改
        WmsMovementOrderDetailDO dbOtherDetail = movementOrderDetailMapper.selectById(otherDetail.getId());
        assertEquals(20L, dbOtherDetail.getOrderId());
        assertEquals(1001L, dbOtherDetail.getSkuId());
    }

    private static WmsMovementOrderSaveReqVO createMovementOrderReqVO(WmsMovementOrderDetailSaveReqVO... details) {
        WmsMovementOrderSaveReqVO reqVO = new WmsMovementOrderSaveReqVO();
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setSourceWarehouseId(100L);
        reqVO.setTargetWarehouseId(200L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsMovementOrderDetailSaveReqVO createMovementOrderDetailReqVO(Long id, Long skuId, String quantity) {
        WmsMovementOrderDetailSaveReqVO reqVO = new WmsMovementOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal("100.00"));
        reqVO.setTotalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")));
        return reqVO;
    }

    private static WmsMovementOrderDetailDO createMovementOrderDetail(Long orderId, Long skuId, String quantity) {
        return WmsMovementOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .sourceWarehouseId(100L)
                .targetWarehouseId(200L)
                .quantity(new BigDecimal(quantity))
                .price(new BigDecimal("100.00"))
                .totalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")))
                .build();
    }

}
