package cn.iocoder.yudao.module.wms.service.order.receipt;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.detail.WmsReceiptOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order.WmsReceiptOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt.WmsReceiptOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.receipt.WmsReceiptOrderDetailMapper;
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
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.RECEIPT_ORDER_DETAIL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link WmsReceiptOrderDetailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsReceiptOrderDetailServiceImpl.class)
public class WmsReceiptOrderDetailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsReceiptOrderDetailServiceImpl receiptOrderDetailService;

    @Resource
    private WmsReceiptOrderDetailMapper receiptOrderDetailMapper;

    @MockBean
    private WmsItemSkuService itemSkuService;

    @Test
    public void testCreateReceiptOrderDetailList_success() {
        // 准备参数
        Long orderId = 10L;
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderReqVO(
                createReceiptOrderDetailReqVO(null, 1001L, "1.00"),
                createReceiptOrderDetailReqVO(null, 1002L, "2.00"));

        // 调用
        receiptOrderDetailService.createReceiptOrderDetailList(orderId, reqVO);
        // 断言：查询不带排序，按 SKU 取明细
        Map<Long, WmsReceiptOrderDetailDO> detailMap = convertMap(
                receiptOrderDetailMapper.selectListByOrderId(orderId), WmsReceiptOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(orderId, detailMap.get(1001L).getOrderId());
        assertEquals(orderId, detailMap.get(1002L).getOrderId());
        assertEquals(0, new BigDecimal("100.00").compareTo(detailMap.get(1001L).getTotalPrice()));
        assertEquals(0, new BigDecimal("200.00").compareTo(detailMap.get(1002L).getTotalPrice()));
    }

    @Test
    public void testCreateReceiptOrderDetailList_ignoreId() {
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderReqVO(
                createReceiptOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用
        receiptOrderDetailService.createReceiptOrderDetailList(10L, reqVO);
        // 断言：传入的编号不被采用，由数据库重新分配
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertNotNull(details.get(0).getId());
        assertNotEquals(999L, details.get(0).getId());
        assertEquals(1001L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateReceiptOrderDetailList_diff() {
        // mock 数据
        Long orderId = 10L;
        WmsReceiptOrderDetailDO detail01 = createReceiptOrderDetail(orderId, 1001L, "1.00");
        WmsReceiptOrderDetailDO detail02 = createReceiptOrderDetail(orderId, 1002L, "2.00");
        receiptOrderDetailMapper.insert(detail01);
        receiptOrderDetailMapper.insert(detail02);
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderReqVO(
                createReceiptOrderDetailReqVO(detail01.getId(), 2001L, "11.00"),
                createReceiptOrderDetailReqVO(null, 2002L, "22.00"));

        // 调用
        receiptOrderDetailService.updateReceiptOrderDetailList(orderId, reqVO);
        // 断言：修改
        WmsReceiptOrderDetailDO dbUpdateDetail = receiptOrderDetailMapper.selectById(detail01.getId());
        assertNotNull(dbUpdateDetail);
        assertEquals(orderId, dbUpdateDetail.getOrderId());
        assertEquals(2001L, dbUpdateDetail.getSkuId());
        assertEquals(0, new BigDecimal("11.00").compareTo(dbUpdateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("1100.00").compareTo(dbUpdateDetail.getTotalPrice()));
        // 断言：新增
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailMapper.selectListByOrderId(orderId);
        assertEquals(2, details.size());
        WmsReceiptOrderDetailDO dbCreateDetail = details.stream()
                .filter(detail -> Long.valueOf(2002L).equals(detail.getSkuId()))
                .findFirst().orElse(null);
        assertNotNull(dbCreateDetail);
        assertEquals(orderId, dbCreateDetail.getOrderId());
        assertEquals(0, new BigDecimal("22.00").compareTo(dbCreateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("2200.00").compareTo(dbCreateDetail.getTotalPrice()));
        // 断言：删除
        assertNull(receiptOrderDetailMapper.selectById(detail02.getId()));
    }

    @Test
    public void testUpdateReceiptOrderDetailList_detailNotExists() {
        // mock 数据（同一张入库单已有的明细）
        WmsReceiptOrderDetailDO oldDetail = createReceiptOrderDetail(10L, 1002L, "2.00");
        receiptOrderDetailMapper.insert(oldDetail);
        // 准备参数
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderReqVO(
                createReceiptOrderDetailReqVO(999L, 1001L, "1.00"));

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderDetailService.updateReceiptOrderDetailList(10L, reqVO),
                RECEIPT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：原明细未被删除，也没有新增明细
        List<WmsReceiptOrderDetailDO> details = receiptOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertEquals(oldDetail.getId(), details.get(0).getId());
        assertEquals(1002L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateReceiptOrderDetailList_detailOfOtherOrder() {
        // mock 数据（另一张入库单的明细）
        WmsReceiptOrderDetailDO otherDetail = createReceiptOrderDetail(20L, 1001L, "1.00");
        receiptOrderDetailMapper.insert(otherDetail);
        // 准备参数：更新入库单 10 的明细，却带了入库单 20 的明细编号
        WmsReceiptOrderSaveReqVO reqVO = createReceiptOrderReqVO(
                createReceiptOrderDetailReqVO(otherDetail.getId(), 2001L, "11.00"));

        // 调用，并断言异常
        assertServiceException(() -> receiptOrderDetailService.updateReceiptOrderDetailList(10L, reqVO),
                RECEIPT_ORDER_DETAIL_NOT_EXISTS);
        // 断言：另一张入库单的明细没有被修改
        WmsReceiptOrderDetailDO dbOtherDetail = receiptOrderDetailMapper.selectById(otherDetail.getId());
        assertEquals(20L, dbOtherDetail.getOrderId());
        assertEquals(1001L, dbOtherDetail.getSkuId());
    }

    private static WmsReceiptOrderSaveReqVO createReceiptOrderReqVO(WmsReceiptOrderDetailSaveReqVO... details) {
        WmsReceiptOrderSaveReqVO reqVO = new WmsReceiptOrderSaveReqVO();
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setWarehouseId(100L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsReceiptOrderDetailSaveReqVO createReceiptOrderDetailReqVO(Long id, Long skuId, String quantity) {
        WmsReceiptOrderDetailSaveReqVO reqVO = new WmsReceiptOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setPrice(new BigDecimal("100.00"));
        reqVO.setTotalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")));
        return reqVO;
    }

    private static WmsReceiptOrderDetailDO createReceiptOrderDetail(Long orderId, Long skuId, String quantity) {
        return WmsReceiptOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .warehouseId(100L)
                .quantity(new BigDecimal(quantity))
                .price(new BigDecimal("100.00"))
                .totalPrice(new BigDecimal(quantity).multiply(new BigDecimal("100.00")))
                .build();
    }

}
