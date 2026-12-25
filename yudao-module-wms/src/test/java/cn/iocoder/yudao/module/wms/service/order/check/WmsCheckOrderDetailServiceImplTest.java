package cn.iocoder.yudao.module.wms.service.order.check;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.order.check.vo.detail.WmsCheckOrderDetailSaveReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.order.check.vo.order.WmsCheckOrderSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.order.check.WmsCheckOrderDetailDO;
import cn.iocoder.yudao.module.wms.dal.mysql.order.check.WmsCheckOrderDetailMapper;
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
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.CHECK_ORDER_DETAIL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link WmsCheckOrderDetailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsCheckOrderDetailServiceImpl.class)
public class WmsCheckOrderDetailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsCheckOrderDetailServiceImpl checkOrderDetailService;

    @Resource
    private WmsCheckOrderDetailMapper checkOrderDetailMapper;

    @MockBean
    private WmsItemSkuService itemSkuService;

    @Test
    public void testCreateCheckOrderDetailList_success() {
        // 准备参数
        Long orderId = 10L;
        WmsCheckOrderSaveReqVO reqVO = createCheckOrderReqVO(
                createCheckOrderDetailReqVO(null, 1001L, "10.00", "9.00"),
                createCheckOrderDetailReqVO(null, 1002L, "20.00", "21.00"));

        // 调用
        checkOrderDetailService.createCheckOrderDetailList(orderId, reqVO);
        // 断言：查询不带排序，按 SKU 取明细
        Map<Long, WmsCheckOrderDetailDO> detailMap = convertMap(
                checkOrderDetailMapper.selectListByOrderId(orderId), WmsCheckOrderDetailDO::getSkuId);
        assertEquals(2, detailMap.size());
        assertEquals(orderId, detailMap.get(1001L).getOrderId());
        assertEquals(orderId, detailMap.get(1002L).getOrderId());
        assertEquals(100L, detailMap.get(1001L).getWarehouseId());
    }

    @Test
    public void testCreateCheckOrderDetailList_ignoreId() {
        // 准备参数
        WmsCheckOrderSaveReqVO reqVO = createCheckOrderReqVO(
                createCheckOrderDetailReqVO(999L, 1001L, "10.00", "9.00"));

        // 调用
        checkOrderDetailService.createCheckOrderDetailList(10L, reqVO);
        // 断言：传入的编号不被采用，由数据库重新分配
        List<WmsCheckOrderDetailDO> details = checkOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertNotNull(details.get(0).getId());
        assertNotEquals(999L, details.get(0).getId());
        assertEquals(1001L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateCheckOrderDetailList_diff() {
        // mock 数据
        Long orderId = 10L;
        WmsCheckOrderDetailDO detail01 = createCheckOrderDetail(orderId, 1001L, "10.00", "9.00");
        WmsCheckOrderDetailDO detail02 = createCheckOrderDetail(orderId, 1002L, "20.00", "21.00");
        checkOrderDetailMapper.insert(detail01);
        checkOrderDetailMapper.insert(detail02);
        // 准备参数
        WmsCheckOrderSaveReqVO reqVO = createCheckOrderReqVO(
                createCheckOrderDetailReqVO(detail01.getId(), 2001L, "11.00", "8.00"),
                createCheckOrderDetailReqVO(null, 2002L, "22.00", "25.00"));

        // 调用
        checkOrderDetailService.updateCheckOrderDetailList(orderId, reqVO);
        // 断言：修改
        WmsCheckOrderDetailDO dbUpdateDetail = checkOrderDetailMapper.selectById(detail01.getId());
        assertNotNull(dbUpdateDetail);
        assertEquals(orderId, dbUpdateDetail.getOrderId());
        assertEquals(2001L, dbUpdateDetail.getSkuId());
        assertEquals(0, new BigDecimal("11.00").compareTo(dbUpdateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("8.00").compareTo(dbUpdateDetail.getCheckQuantity()));
        assertEquals(0, new BigDecimal("100.00").compareTo(dbUpdateDetail.getPrice()));
        assertEquals(100L, dbUpdateDetail.getWarehouseId());
        // 断言：新增
        List<WmsCheckOrderDetailDO> details = checkOrderDetailMapper.selectListByOrderId(orderId);
        assertEquals(2, details.size());
        WmsCheckOrderDetailDO dbCreateDetail = details.stream()
                .filter(detail -> Long.valueOf(2002L).equals(detail.getSkuId()))
                .findFirst().orElse(null);
        assertNotNull(dbCreateDetail);
        assertEquals(orderId, dbCreateDetail.getOrderId());
        assertEquals(0, new BigDecimal("22.00").compareTo(dbCreateDetail.getQuantity()));
        assertEquals(0, new BigDecimal("25.00").compareTo(dbCreateDetail.getCheckQuantity()));
        // 断言：删除
        assertNull(checkOrderDetailMapper.selectById(detail02.getId()));
    }

    @Test
    public void testUpdateCheckOrderDetailList_detailNotExists() {
        // mock 数据（同一张盘库单已有的明细）
        WmsCheckOrderDetailDO oldDetail = createCheckOrderDetail(10L, 1002L, "20.00", "21.00");
        checkOrderDetailMapper.insert(oldDetail);
        // 准备参数
        WmsCheckOrderSaveReqVO reqVO = createCheckOrderReqVO(
                createCheckOrderDetailReqVO(999L, 1001L, "10.00", "9.00"));

        // 调用，并断言异常
        assertServiceException(() -> checkOrderDetailService.updateCheckOrderDetailList(10L, reqVO),
                CHECK_ORDER_DETAIL_NOT_EXISTS);
        // 断言：原明细未被删除，也没有新增明细
        List<WmsCheckOrderDetailDO> details = checkOrderDetailMapper.selectListByOrderId(10L);
        assertEquals(1, details.size());
        assertEquals(oldDetail.getId(), details.get(0).getId());
        assertEquals(1002L, details.get(0).getSkuId());
    }

    @Test
    public void testUpdateCheckOrderDetailList_detailOfOtherOrder() {
        // mock 数据（另一张盘库单的明细）
        WmsCheckOrderDetailDO otherDetail = createCheckOrderDetail(20L, 1001L, "10.00", "9.00");
        checkOrderDetailMapper.insert(otherDetail);
        // 准备参数：更新盘库单 10 的明细，却带了盘库单 20 的明细编号
        WmsCheckOrderSaveReqVO reqVO = createCheckOrderReqVO(
                createCheckOrderDetailReqVO(otherDetail.getId(), 2001L, "11.00", "8.00"));

        // 调用，并断言异常
        assertServiceException(() -> checkOrderDetailService.updateCheckOrderDetailList(10L, reqVO),
                CHECK_ORDER_DETAIL_NOT_EXISTS);
        // 断言：另一张盘库单的明细没有被修改
        WmsCheckOrderDetailDO dbOtherDetail = checkOrderDetailMapper.selectById(otherDetail.getId());
        assertEquals(20L, dbOtherDetail.getOrderId());
        assertEquals(1001L, dbOtherDetail.getSkuId());
    }

    private static WmsCheckOrderSaveReqVO createCheckOrderReqVO(WmsCheckOrderDetailSaveReqVO... details) {
        WmsCheckOrderSaveReqVO reqVO = new WmsCheckOrderSaveReqVO();
        reqVO.setOrderTime(LocalDateTime.of(2026, 5, 12, 0, 0));
        reqVO.setWarehouseId(100L);
        reqVO.setDetails(Arrays.asList(details));
        return reqVO;
    }

    private static WmsCheckOrderDetailSaveReqVO createCheckOrderDetailReqVO(Long id, Long skuId,
                                                                           String quantity, String checkQuantity) {
        WmsCheckOrderDetailSaveReqVO reqVO = new WmsCheckOrderDetailSaveReqVO();
        reqVO.setId(id);
        reqVO.setSkuId(skuId);
        reqVO.setInventoryId(300L);
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setCheckQuantity(new BigDecimal(checkQuantity));
        reqVO.setPrice(new BigDecimal("100.00"));
        return reqVO;
    }

    private static WmsCheckOrderDetailDO createCheckOrderDetail(Long orderId, Long skuId,
                                                               String quantity, String checkQuantity) {
        return WmsCheckOrderDetailDO.builder()
                .orderId(orderId)
                .skuId(skuId)
                .warehouseId(100L)
                .inventoryId(300L)
                .quantity(new BigDecimal(quantity))
                .checkQuantity(new BigDecimal(checkQuantity))
                .price(new BigDecimal("100.00"))
                .build();
    }

}
