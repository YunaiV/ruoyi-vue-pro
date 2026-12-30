package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.out.ErpSaleOutPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOutItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOutMapper;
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
 * {@link ErpSaleOutServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页的收款状态、可收款筛选和按出库项连表后的去重，以及删除后按订单项汇总出库数量
 *
 * 编排、金额计算等分支见 {@link ErpSaleOutServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpSaleOutServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpSaleOutServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpSaleOutService saleOutService;

    @Resource
    private ErpSaleOutMapper saleOutMapper;
    @Resource
    private ErpSaleOutItemMapper saleOutItemMapper;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpWarehouseService warehouseService;
    @MockitoBean
    private ErpSaleOrderService saleOrderService;
    @MockitoBean
    private ErpAccountService accountService;
    @MockitoBean
    private ErpStockRecordService stockRecordService;

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testGetSaleOutPage_receiptStatus() {
        // mock 数据：出库单总金额都是 100，分别是未收款、部分收款、全部收款
        ErpSaleOutDO noneSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "0");
        ErpSaleOutDO partSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "40");
        ErpSaleOutDO allSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "100");

        // 调用：分别按未收款、部分收款、全部收款筛选
        List<Long> noneIds = getPageIds(
                new ErpSaleOutPageReqVO().setReceiptStatus(ErpSaleOutPageReqVO.RECEIPT_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpSaleOutPageReqVO().setReceiptStatus(ErpSaleOutPageReqVO.RECEIPT_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpSaleOutPageReqVO().setReceiptStatus(ErpSaleOutPageReqVO.RECEIPT_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneSaleOut.getId()), noneIds);
        assertEquals(Collections.singletonList(partSaleOut.getId()), partIds);
        assertEquals(Collections.singletonList(allSaleOut.getId()), allIds);
    }

    @Test
    public void testGetSaleOutPage_receiptEnable() {
        // mock 数据：已审核且未全部收款的出库单可收款
        ErpSaleOutDO enableSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "40");
        // mock 数据：未审核、已全部收款的出库单不可收款
        insertSaleOut(ErpAuditStatus.PROCESS, "40");
        insertSaleOut(ErpAuditStatus.APPROVE, "100");

        // 调用
        List<Long> ids = getPageIds(new ErpSaleOutPageReqVO().setReceiptEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableSaleOut.getId()), ids);
    }

    @Test
    public void testGetSaleOutPage_warehouseIdAndProductId() {
        // mock 数据：出库单 1 在仓库 2 有两个产品 100 的出库项
        ErpSaleOutDO saleOut = insertSaleOut(ErpAuditStatus.APPROVE, "0");
        // mock 数据：出库单 2 的产品 100 在仓库 3
        ErpSaleOutDO otherSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "0");
        // mock 数据：出库单 3 的仓库 2、产品 100 分别落在两个不同的出库项上
        ErpSaleOutDO splitSaleOut = insertSaleOut(ErpAuditStatus.APPROVE, "0");
        saleOutItemMapper.insertBatch(Arrays.asList(
                new ErpSaleOutItemDO().setOutId(saleOut.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpSaleOutItemDO().setOutId(saleOut.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpSaleOutItemDO().setOutId(saleOut.getId()).setWarehouseId(3L).setProductId(200L),
                new ErpSaleOutItemDO().setOutId(otherSaleOut.getId()).setWarehouseId(3L).setProductId(100L),
                new ErpSaleOutItemDO().setOutId(splitSaleOut.getId()).setWarehouseId(2L).setProductId(200L),
                new ErpSaleOutItemDO().setOutId(splitSaleOut.getId()).setWarehouseId(3L).setProductId(100L)));

        // 调用：同时按仓库、产品筛选
        PageResult<ErpSaleOutDO> pageResult = saleOutService.getSaleOutPage(
                new ErpSaleOutPageReqVO().setWarehouseId(2L).setProductId(100L));
        // 断言：仓库、产品要落在同一个出库项上；同一出库单命中多个出库项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(saleOut.getId()),
                convertList(pageResult.getList(), ErpSaleOutDO::getId));
        assertEquals(1L, pageResult.getTotal());

        // 调用：只按产品筛选
        List<Long> productIds = getPageIds(new ErpSaleOutPageReqVO().setProductId(100L));
        // 断言：三张出库单都有产品 100，按编号倒序
        assertEquals(Arrays.asList(splitSaleOut.getId(), otherSaleOut.getId(), saleOut.getId()), productIds);
    }

    @Test
    public void testDeleteSaleOutList_success() {
        // mock 数据：销售订单 10 下有两张已审核的出库单，订单项 101 合计 3.5 个，订单项 102 合计 3 个；另有一条已删除的出库项
        ErpSaleOutDO approveSaleOut1 = insertSaleOut(10L, ErpAuditStatus.APPROVE);
        ErpSaleOutDO approveSaleOut2 = insertSaleOut(10L, ErpAuditStatus.APPROVE);
        insertItem(approveSaleOut1.getId(), 101L, "1.5");
        insertItem(approveSaleOut2.getId(), 101L, "2");
        insertItem(approveSaleOut1.getId(), 102L, "3");
        ErpSaleOutItemDO deletedItem = insertItem(approveSaleOut1.getId(), 102L, "1000");
        saleOutItemMapper.deleteById(deletedItem.getId());
        // mock 数据：其它销售订单的出库单，不参与汇总
        ErpSaleOutDO otherSaleOut = insertSaleOut(11L, ErpAuditStatus.APPROVE);
        insertItem(otherSaleOut.getId(), 101L, "100");
        // mock 数据：要删除的未审核出库单
        ErpSaleOutDO saleOut = insertSaleOut(10L, ErpAuditStatus.PROCESS);
        ErpSaleOutItemDO item = insertItem(saleOut.getId(), 101L, "10000");

        // 调用
        saleOutService.deleteSaleOutList(Collections.singletonList(saleOut.getId()));
        // 断言：出库单、出库项被删除
        assertNull(saleOutMapper.selectById(saleOut.getId()));
        assertNull(saleOutItemMapper.selectById(item.getId()));
        // 断言：按剩下的出库单汇总后回写销售订单的出库数量；被删除的出库单和出库项、其它销售订单的出库单都不计入
        verify(saleOrderService).updateSaleOrderOutCount(eq(10L), argThat(countMap -> countMap.size() == 2
                && new BigDecimal("3.5").compareTo(countMap.get(101L)) == 0
                && new BigDecimal("3").compareTo(countMap.get(102L)) == 0));
    }

    @Test
    public void testDeleteSaleOutList_noRemain() {
        // mock 数据：销售订单 10 下只有一张未审核的出库单
        ErpSaleOutDO saleOut = insertSaleOut(10L, ErpAuditStatus.PROCESS);
        insertItem(saleOut.getId(), 101L, "2");

        // 调用
        saleOutService.deleteSaleOutList(Collections.singletonList(saleOut.getId()));
        // 断言：没有剩下的出库单，回写的出库数量是空的
        verify(saleOrderService).updateSaleOrderOutCount(10L, Collections.emptyMap());
    }

    private ErpSaleOutDO insertSaleOut(ErpAuditStatus status, String receiptPrice) {
        ErpSaleOutDO saleOut = new ErpSaleOutDO().setStatus(status.getStatus())
                .setTotalPrice(new BigDecimal("100")).setReceiptPrice(new BigDecimal(receiptPrice));
        saleOutMapper.insert(saleOut);
        return saleOut;
    }

    private ErpSaleOutDO insertSaleOut(Long orderId, ErpAuditStatus status) {
        ErpSaleOutDO saleOut = new ErpSaleOutDO().setOrderId(orderId).setStatus(status.getStatus());
        saleOutMapper.insert(saleOut);
        return saleOut;
    }

    private ErpSaleOutItemDO insertItem(Long saleOutId, Long orderItemId, String count) {
        ErpSaleOutItemDO item = new ErpSaleOutItemDO().setOutId(saleOutId).setOrderItemId(orderItemId)
                .setCount(new BigDecimal(count));
        saleOutItemMapper.insert(item);
        return item;
    }

    private List<Long> getPageIds(ErpSaleOutPageReqVO reqVO) {
        PageResult<ErpSaleOutDO> pageResult = saleOutService.getSaleOutPage(reqVO);
        return convertList(pageResult.getList(), ErpSaleOutDO::getId);
    }

}
