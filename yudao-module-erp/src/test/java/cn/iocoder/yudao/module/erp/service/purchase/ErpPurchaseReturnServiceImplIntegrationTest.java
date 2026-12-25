package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.returns.ErpPurchaseReturnPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockRecordService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * {@link ErpPurchaseReturnServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页的退款状态、可退款筛选和按退货项连表后的去重，以及删除后按订单项汇总退货数量
 *
 * 编排、金额计算等分支见 {@link ErpPurchaseReturnServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpPurchaseReturnServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpPurchaseReturnServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpPurchaseReturnService purchaseReturnService;

    @Resource
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Resource
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpPurchaseOrderService purchaseOrderService;
    @MockitoBean
    private ErpAccountService accountService;
    @MockitoBean
    private ErpWarehouseService warehouseService;
    @MockitoBean
    private ErpStockRecordService stockRecordService;

    @Test
    public void testGetPurchaseReturnPage_refundStatus() {
        // mock 数据：退货单总金额都是 100，分别是未退款、部分退款、全部退款
        ErpPurchaseReturnDO nonePurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "0");
        ErpPurchaseReturnDO partPurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "40");
        ErpPurchaseReturnDO allPurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "100");

        // 调用：分别按未退款、部分退款、全部退款筛选
        List<Long> noneIds = getPageIds(
                new ErpPurchaseReturnPageReqVO().setRefundStatus(ErpPurchaseReturnPageReqVO.REFUND_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpPurchaseReturnPageReqVO().setRefundStatus(ErpPurchaseReturnPageReqVO.REFUND_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpPurchaseReturnPageReqVO().setRefundStatus(ErpPurchaseReturnPageReqVO.REFUND_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(nonePurchaseReturn.getId()), noneIds);
        assertEquals(Collections.singletonList(partPurchaseReturn.getId()), partIds);
        assertEquals(Collections.singletonList(allPurchaseReturn.getId()), allIds);
    }

    @Test
    public void testGetPurchaseReturnPage_refundEnable() {
        // mock 数据：已审核且未全部退款的退货单可退款
        ErpPurchaseReturnDO enablePurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "40");
        // mock 数据：未审核、已全部退款的退货单不可退款
        insertPurchaseReturn(ErpAuditStatus.PROCESS, "40");
        insertPurchaseReturn(ErpAuditStatus.APPROVE, "100");

        // 调用
        List<Long> ids = getPageIds(new ErpPurchaseReturnPageReqVO().setRefundEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enablePurchaseReturn.getId()), ids);
    }

    @Test
    public void testGetPurchaseReturnPage_warehouseIdAndProductId() {
        // mock 数据：退货单 1 在仓库 2 有两个产品 100 的退货项
        ErpPurchaseReturnDO purchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：退货单 2 的产品 100 在仓库 3
        ErpPurchaseReturnDO otherPurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：退货单 3 的仓库 2、产品 100 分别落在两个不同的退货项上
        ErpPurchaseReturnDO splitPurchaseReturn = insertPurchaseReturn(ErpAuditStatus.APPROVE, "0");
        purchaseReturnItemMapper.insertBatch(Arrays.asList(
                new ErpPurchaseReturnItemDO().setReturnId(purchaseReturn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpPurchaseReturnItemDO().setReturnId(purchaseReturn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpPurchaseReturnItemDO().setReturnId(purchaseReturn.getId()).setWarehouseId(3L).setProductId(200L),
                new ErpPurchaseReturnItemDO().setReturnId(otherPurchaseReturn.getId()).setWarehouseId(3L).setProductId(100L),
                new ErpPurchaseReturnItemDO().setReturnId(splitPurchaseReturn.getId()).setWarehouseId(2L).setProductId(200L),
                new ErpPurchaseReturnItemDO().setReturnId(splitPurchaseReturn.getId()).setWarehouseId(3L).setProductId(100L)));

        // 调用：同时按仓库、产品筛选
        PageResult<ErpPurchaseReturnDO> pageResult = purchaseReturnService.getPurchaseReturnPage(
                new ErpPurchaseReturnPageReqVO().setWarehouseId(2L).setProductId(100L));
        // 断言：仓库、产品要落在同一个退货项上；同一退货单命中多个退货项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(purchaseReturn.getId()),
                convertList(pageResult.getList(), ErpPurchaseReturnDO::getId));
        assertEquals(1L, pageResult.getTotal());

        // 调用：只按产品筛选
        List<Long> productIds = getPageIds(new ErpPurchaseReturnPageReqVO().setProductId(100L));
        // 断言：三张退货单都有产品 100，按编号倒序
        assertEquals(Arrays.asList(splitPurchaseReturn.getId(), otherPurchaseReturn.getId(), purchaseReturn.getId()), productIds);
    }

    @Test
    public void testDeletePurchaseReturnList_success() {
        // mock 数据：采购订单 10 下有两张已审核的退货单，订单项 101 合计 3.5 个，订单项 102 合计 3 个；另有一条已删除的退货项
        ErpPurchaseReturnDO approvePurchaseReturn1 = insertPurchaseReturn(10L, ErpAuditStatus.APPROVE);
        ErpPurchaseReturnDO approvePurchaseReturn2 = insertPurchaseReturn(10L, ErpAuditStatus.APPROVE);
        insertItem(approvePurchaseReturn1.getId(), 101L, "1.5");
        insertItem(approvePurchaseReturn2.getId(), 101L, "2");
        insertItem(approvePurchaseReturn1.getId(), 102L, "3");
        ErpPurchaseReturnItemDO deletedItem = insertItem(approvePurchaseReturn1.getId(), 102L, "1000");
        purchaseReturnItemMapper.deleteById(deletedItem.getId());
        // mock 数据：其它采购订单的退货单，不参与汇总
        ErpPurchaseReturnDO otherPurchaseReturn = insertPurchaseReturn(11L, ErpAuditStatus.APPROVE);
        insertItem(otherPurchaseReturn.getId(), 101L, "100");
        // mock 数据：要删除的未审核退货单
        ErpPurchaseReturnDO purchaseReturn = insertPurchaseReturn(10L, ErpAuditStatus.PROCESS);
        ErpPurchaseReturnItemDO item = insertItem(purchaseReturn.getId(), 101L, "10000");

        // 调用
        purchaseReturnService.deletePurchaseReturnList(Collections.singletonList(purchaseReturn.getId()));
        // 断言：退货单、退货项被删除
        assertNull(purchaseReturnMapper.selectById(purchaseReturn.getId()));
        assertNull(purchaseReturnItemMapper.selectById(item.getId()));
        // 断言：按剩下的退货单汇总后回写采购订单的退货数量；被删除的退货单和退货项、其它采购订单的退货单都不计入
        verify(purchaseOrderService).updatePurchaseOrderReturnCount(eq(10L), argThat(countMap -> countMap.size() == 2
                && new BigDecimal("3.5").compareTo(countMap.get(101L)) == 0
                && new BigDecimal("3").compareTo(countMap.get(102L)) == 0));
    }

    @Test
    public void testDeletePurchaseReturnList_noRemain() {
        // mock 数据：采购订单 10 下只有一张未审核的退货单
        ErpPurchaseReturnDO purchaseReturn = insertPurchaseReturn(10L, ErpAuditStatus.PROCESS);
        insertItem(purchaseReturn.getId(), 101L, "2");

        // 调用
        purchaseReturnService.deletePurchaseReturnList(Collections.singletonList(purchaseReturn.getId()));
        // 断言：没有剩下的退货单，回写的退货数量是空的
        verify(purchaseOrderService).updatePurchaseOrderReturnCount(10L, Collections.emptyMap());
    }

    private ErpPurchaseReturnDO insertPurchaseReturn(ErpAuditStatus status, String refundPrice) {
        ErpPurchaseReturnDO purchaseReturn = new ErpPurchaseReturnDO().setStatus(status.getStatus())
                .setTotalPrice(new BigDecimal("100")).setRefundPrice(new BigDecimal(refundPrice));
        purchaseReturnMapper.insert(purchaseReturn);
        return purchaseReturn;
    }

    private ErpPurchaseReturnDO insertPurchaseReturn(Long orderId, ErpAuditStatus status) {
        ErpPurchaseReturnDO purchaseReturn = new ErpPurchaseReturnDO().setOrderId(orderId).setStatus(status.getStatus());
        purchaseReturnMapper.insert(purchaseReturn);
        return purchaseReturn;
    }

    private ErpPurchaseReturnItemDO insertItem(Long purchaseReturnId, Long orderItemId, String count) {
        ErpPurchaseReturnItemDO item = new ErpPurchaseReturnItemDO().setReturnId(purchaseReturnId).setOrderItemId(orderItemId)
                .setCount(new BigDecimal(count));
        purchaseReturnItemMapper.insert(item);
        return item;
    }

    private List<Long> getPageIds(ErpPurchaseReturnPageReqVO reqVO) {
        PageResult<ErpPurchaseReturnDO> pageResult = purchaseReturnService.getPurchaseReturnPage(reqVO);
        return convertList(pageResult.getList(), ErpPurchaseReturnDO::getId);
    }

}
