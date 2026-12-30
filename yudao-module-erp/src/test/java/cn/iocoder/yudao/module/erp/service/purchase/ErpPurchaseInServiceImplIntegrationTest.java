package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockRecordService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseInServiceImpl} 的数据库单元测试类：使用真实的 Mapper 与事务，核对写入后失败的回滚，分页的付款状态、可付款筛选和按入库项连表后的去重，以及删除后按订单项汇总入库数量
 *
 * 编排、金额计算等分支见 {@link ErpPurchaseInServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpPurchaseInServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpPurchaseInServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpPurchaseInService purchaseInService;

    @Resource
    private ErpPurchaseInMapper purchaseInMapper;
    @Resource
    private ErpPurchaseInItemMapper purchaseInItemMapper;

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

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreatePurchaseIn_exceedOrderItemCountRollback() {
        // mock 数据：采购订单 10 下已有一张入库单，占用订单项 101 的 2 个
        // 超量校验按该订单下全部入库单汇总是现状（清单 ERP-14 待确认），这里只用它在主表、子表写入后触发失败
        ErpPurchaseInDO existsPurchaseIn = new ErpPurchaseInDO().setNo("CGRK001").setOrderId(10L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus());
        purchaseInMapper.insert(existsPurchaseIn);
        ErpPurchaseInItemDO existsPurchaseInItem = new ErpPurchaseInItemDO().setInId(existsPurchaseIn.getId())
                .setOrderItemId(101L).setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("2"));
        purchaseInItemMapper.insert(existsPurchaseInItem);
        // 准备参数（再入库 2 个，合计 4 个）
        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO().setOrderId(10L).setInTime(LocalDateTime.now())
                .setOtherPrice(BigDecimal.ZERO)
                .setItems(Collections.singletonList(new ErpPurchaseInSaveReqVO.Item().setOrderItemId(101L)
                        .setWarehouseId(2L).setProductId(1000L).setProductUnitId(7L)
                        .setProductPrice(new BigDecimal("10.00")).setCount(new BigDecimal("2"))));
        // mock 方法（采购订单、产品；订单项 101 的数量是 3）
        when(purchaseOrderService.validatePurchaseOrder(10L)).thenReturn(
                new ErpPurchaseOrderDO().setId(10L).setNo("CGDD001").setSupplierId(60L));
        ErpProductDO product = new ErpProductDO().setId(1000L).setName("苹果").setUnitId(7L);
        when(productService.validateProductList(Collections.singleton(1000L)))
                .thenReturn(Collections.singletonList(product));
        when(productService.getProduct(1000L)).thenReturn(product);
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(10L)).thenReturn(Collections.singletonList(
                new ErpPurchaseOrderItemDO().setId(101L).setProductId(1000L).setCount(new BigDecimal("3"))));

        // 调用，并断言异常
        assertServiceException(() -> purchaseInService.createPurchaseIn(reqVO),
                PURCHASE_ORDER_ITEM_IN_FAIL_PRODUCT_EXCEED, "苹果", new BigDecimal("3"));
        // 断言：已写入的入库单、入库项随事务回滚，只剩预置的那一张
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectList();
        assertEquals(1, purchaseIns.size());
        assertEquals(existsPurchaseIn.getId(), purchaseIns.get(0).getId());
        List<ErpPurchaseInItemDO> purchaseInItems = purchaseInItemMapper.selectList();
        assertEquals(1, purchaseInItems.size());
        assertEquals(existsPurchaseInItem.getId(), purchaseInItems.get(0).getId());
        // 断言：没有回写采购订单的入库数量
        verify(purchaseOrderService, never()).updatePurchaseOrderInCount(any(), any());
    }

    @Test
    public void testGetPurchaseInPage_paymentStatus() {
        // mock 数据：入库单总金额都是 100，分别是未付款、部分付款、全部付款
        ErpPurchaseInDO nonePurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "0");
        ErpPurchaseInDO partPurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "40");
        ErpPurchaseInDO allPurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "100");

        // 调用：分别按未付款、部分付款、全部付款筛选
        List<Long> noneIds = getPageIds(
                new ErpPurchaseInPageReqVO().setPaymentStatus(ErpPurchaseInPageReqVO.PAYMENT_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpPurchaseInPageReqVO().setPaymentStatus(ErpPurchaseInPageReqVO.PAYMENT_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpPurchaseInPageReqVO().setPaymentStatus(ErpPurchaseInPageReqVO.PAYMENT_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(nonePurchaseIn.getId()), noneIds);
        assertEquals(Collections.singletonList(partPurchaseIn.getId()), partIds);
        assertEquals(Collections.singletonList(allPurchaseIn.getId()), allIds);
    }

    @Test
    public void testGetPurchaseInPage_paymentEnable() {
        // mock 数据：已审核且未全部付款的入库单可付款
        ErpPurchaseInDO enablePurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "40");
        // mock 数据：未审核、已全部付款的入库单不可付款
        insertPurchaseIn(ErpAuditStatus.PROCESS, "40");
        insertPurchaseIn(ErpAuditStatus.APPROVE, "100");

        // 调用
        List<Long> ids = getPageIds(new ErpPurchaseInPageReqVO().setPaymentEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enablePurchaseIn.getId()), ids);
    }

    @Test
    public void testGetPurchaseInPage_warehouseIdAndProductId() {
        // mock 数据：入库单 1 在仓库 2 有两个产品 100 的入库项
        ErpPurchaseInDO purchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：入库单 2 的产品 100 在仓库 3
        ErpPurchaseInDO otherPurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：入库单 3 的仓库 2、产品 100 分别落在两个不同的入库项上
        ErpPurchaseInDO splitPurchaseIn = insertPurchaseIn(ErpAuditStatus.APPROVE, "0");
        purchaseInItemMapper.insertBatch(Arrays.asList(
                new ErpPurchaseInItemDO().setInId(purchaseIn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpPurchaseInItemDO().setInId(purchaseIn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpPurchaseInItemDO().setInId(purchaseIn.getId()).setWarehouseId(3L).setProductId(200L),
                new ErpPurchaseInItemDO().setInId(otherPurchaseIn.getId()).setWarehouseId(3L).setProductId(100L),
                new ErpPurchaseInItemDO().setInId(splitPurchaseIn.getId()).setWarehouseId(2L).setProductId(200L),
                new ErpPurchaseInItemDO().setInId(splitPurchaseIn.getId()).setWarehouseId(3L).setProductId(100L)));

        // 调用：同时按仓库、产品筛选
        PageResult<ErpPurchaseInDO> pageResult = purchaseInService.getPurchaseInPage(
                new ErpPurchaseInPageReqVO().setWarehouseId(2L).setProductId(100L));
        // 断言：仓库、产品要落在同一个入库项上；同一入库单命中多个入库项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(purchaseIn.getId()),
                convertList(pageResult.getList(), ErpPurchaseInDO::getId));
        assertEquals(1L, pageResult.getTotal());

        // 调用：只按产品筛选
        List<Long> productIds = getPageIds(new ErpPurchaseInPageReqVO().setProductId(100L));
        // 断言：三张入库单都有产品 100，按编号倒序
        assertEquals(Arrays.asList(splitPurchaseIn.getId(), otherPurchaseIn.getId(), purchaseIn.getId()), productIds);
    }

    @Test
    public void testDeletePurchaseInList_success() {
        // mock 数据：采购订单 10 下有两张已审核的入库单，订单项 101 合计 3.5 个，订单项 102 合计 3 个；另有一条已删除的入库项
        ErpPurchaseInDO approvePurchaseIn1 = insertPurchaseIn(10L, ErpAuditStatus.APPROVE);
        ErpPurchaseInDO approvePurchaseIn2 = insertPurchaseIn(10L, ErpAuditStatus.APPROVE);
        insertItem(approvePurchaseIn1.getId(), 101L, "1.5");
        insertItem(approvePurchaseIn2.getId(), 101L, "2");
        insertItem(approvePurchaseIn1.getId(), 102L, "3");
        ErpPurchaseInItemDO deletedItem = insertItem(approvePurchaseIn1.getId(), 102L, "1000");
        purchaseInItemMapper.deleteById(deletedItem.getId());
        // mock 数据：其它采购订单的入库单，不参与汇总
        ErpPurchaseInDO otherPurchaseIn = insertPurchaseIn(11L, ErpAuditStatus.APPROVE);
        insertItem(otherPurchaseIn.getId(), 101L, "100");
        // mock 数据：要删除的未审核入库单
        ErpPurchaseInDO purchaseIn = insertPurchaseIn(10L, ErpAuditStatus.PROCESS);
        ErpPurchaseInItemDO item = insertItem(purchaseIn.getId(), 101L, "10000");

        // 调用
        purchaseInService.deletePurchaseInList(Collections.singletonList(purchaseIn.getId()));
        // 断言：入库单、入库项被删除
        assertNull(purchaseInMapper.selectById(purchaseIn.getId()));
        assertNull(purchaseInItemMapper.selectById(item.getId()));
        // 断言：按剩下的入库单汇总后回写采购订单的入库数量；被删除的入库单和入库项、其它采购订单的入库单都不计入
        verify(purchaseOrderService).updatePurchaseOrderInCount(eq(10L), argThat(countMap -> countMap.size() == 2
                && new BigDecimal("3.5").compareTo(countMap.get(101L)) == 0
                && new BigDecimal("3").compareTo(countMap.get(102L)) == 0));
    }

    @Test
    public void testDeletePurchaseInList_noRemain() {
        // mock 数据：采购订单 10 下只有一张未审核的入库单
        ErpPurchaseInDO purchaseIn = insertPurchaseIn(10L, ErpAuditStatus.PROCESS);
        insertItem(purchaseIn.getId(), 101L, "2");

        // 调用
        purchaseInService.deletePurchaseInList(Collections.singletonList(purchaseIn.getId()));
        // 断言：没有剩下的入库单，回写的入库数量是空的
        verify(purchaseOrderService).updatePurchaseOrderInCount(10L, Collections.emptyMap());
    }

    private ErpPurchaseInDO insertPurchaseIn(ErpAuditStatus status, String paymentPrice) {
        ErpPurchaseInDO purchaseIn = new ErpPurchaseInDO().setStatus(status.getStatus())
                .setTotalPrice(new BigDecimal("100")).setPaymentPrice(new BigDecimal(paymentPrice));
        purchaseInMapper.insert(purchaseIn);
        return purchaseIn;
    }

    private ErpPurchaseInDO insertPurchaseIn(Long orderId, ErpAuditStatus status) {
        ErpPurchaseInDO purchaseIn = new ErpPurchaseInDO().setOrderId(orderId).setStatus(status.getStatus());
        purchaseInMapper.insert(purchaseIn);
        return purchaseIn;
    }

    private ErpPurchaseInItemDO insertItem(Long purchaseInId, Long orderItemId, String count) {
        ErpPurchaseInItemDO item = new ErpPurchaseInItemDO().setInId(purchaseInId).setOrderItemId(orderItemId)
                .setCount(new BigDecimal(count));
        purchaseInItemMapper.insert(item);
        return item;
    }

    private List<Long> getPageIds(ErpPurchaseInPageReqVO reqVO) {
        PageResult<ErpPurchaseInDO> pageResult = purchaseInService.getPurchaseInPage(reqVO);
        return convertList(pageResult.getList(), ErpPurchaseInDO::getId);
    }

}
