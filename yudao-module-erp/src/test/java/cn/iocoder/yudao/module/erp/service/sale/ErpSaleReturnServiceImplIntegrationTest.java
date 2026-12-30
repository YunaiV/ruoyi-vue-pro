package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.returns.ErpSaleReturnPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleReturnMapper;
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
 * {@link ErpSaleReturnServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页的退款状态、可退款筛选和按退货项连表后的去重，以及删除后按订单项汇总退货数量
 *
 * 编排、金额计算等分支见 {@link ErpSaleReturnServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpSaleReturnServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpSaleReturnServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpSaleReturnService saleReturnService;

    @Resource
    private ErpSaleReturnMapper saleReturnMapper;
    @Resource
    private ErpSaleReturnItemMapper saleReturnItemMapper;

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
    public void testGetSaleReturnPage_refundStatus() {
        // mock 数据：退货单总金额都是 100，分别是未退款、部分退款、全部退款
        ErpSaleReturnDO noneSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "0");
        ErpSaleReturnDO partSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "40");
        ErpSaleReturnDO allSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "100");

        // 调用：分别按未退款、部分退款、全部退款筛选
        List<Long> noneIds = getPageIds(
                new ErpSaleReturnPageReqVO().setRefundStatus(ErpSaleReturnPageReqVO.REFUND_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpSaleReturnPageReqVO().setRefundStatus(ErpSaleReturnPageReqVO.REFUND_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpSaleReturnPageReqVO().setRefundStatus(ErpSaleReturnPageReqVO.REFUND_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneSaleReturn.getId()), noneIds);
        assertEquals(Collections.singletonList(partSaleReturn.getId()), partIds);
        assertEquals(Collections.singletonList(allSaleReturn.getId()), allIds);
    }

    @Test
    public void testGetSaleReturnPage_refundEnable() {
        // mock 数据：已审核且未全部退款的退货单可退款
        ErpSaleReturnDO enableSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "40");
        // mock 数据：未审核、已全部退款的退货单不可退款
        insertSaleReturn(ErpAuditStatus.PROCESS, "40");
        insertSaleReturn(ErpAuditStatus.APPROVE, "100");

        // 调用
        List<Long> ids = getPageIds(new ErpSaleReturnPageReqVO().setRefundEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableSaleReturn.getId()), ids);
    }

    @Test
    public void testGetSaleReturnPage_warehouseIdAndProductId() {
        // mock 数据：退货单 1 在仓库 2 有两个产品 100 的退货项
        ErpSaleReturnDO saleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：退货单 2 的产品 100 在仓库 3
        ErpSaleReturnDO otherSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "0");
        // mock 数据：退货单 3 的仓库 2、产品 100 分别落在两个不同的退货项上
        ErpSaleReturnDO splitSaleReturn = insertSaleReturn(ErpAuditStatus.APPROVE, "0");
        saleReturnItemMapper.insertBatch(Arrays.asList(
                new ErpSaleReturnItemDO().setReturnId(saleReturn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpSaleReturnItemDO().setReturnId(saleReturn.getId()).setWarehouseId(2L).setProductId(100L),
                new ErpSaleReturnItemDO().setReturnId(saleReturn.getId()).setWarehouseId(3L).setProductId(200L),
                new ErpSaleReturnItemDO().setReturnId(otherSaleReturn.getId()).setWarehouseId(3L).setProductId(100L),
                new ErpSaleReturnItemDO().setReturnId(splitSaleReturn.getId()).setWarehouseId(2L).setProductId(200L),
                new ErpSaleReturnItemDO().setReturnId(splitSaleReturn.getId()).setWarehouseId(3L).setProductId(100L)));

        // 调用：同时按仓库、产品筛选
        PageResult<ErpSaleReturnDO> pageResult = saleReturnService.getSaleReturnPage(
                new ErpSaleReturnPageReqVO().setWarehouseId(2L).setProductId(100L));
        // 断言：仓库、产品要落在同一个退货项上；同一退货单命中多个退货项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(saleReturn.getId()),
                convertList(pageResult.getList(), ErpSaleReturnDO::getId));
        assertEquals(1L, pageResult.getTotal());

        // 调用：只按产品筛选
        List<Long> productIds = getPageIds(new ErpSaleReturnPageReqVO().setProductId(100L));
        // 断言：三张退货单都有产品 100，按编号倒序
        assertEquals(Arrays.asList(splitSaleReturn.getId(), otherSaleReturn.getId(), saleReturn.getId()), productIds);
    }

    @Test
    public void testDeleteSaleReturnList_success() {
        // mock 数据：销售订单 10 下有两张已审核的退货单，订单项 101 合计 3.5 个，订单项 102 合计 3 个；另有一条已删除的退货项
        ErpSaleReturnDO approveSaleReturn1 = insertSaleReturn(10L, ErpAuditStatus.APPROVE);
        ErpSaleReturnDO approveSaleReturn2 = insertSaleReturn(10L, ErpAuditStatus.APPROVE);
        insertItem(approveSaleReturn1.getId(), 101L, "1.5");
        insertItem(approveSaleReturn2.getId(), 101L, "2");
        insertItem(approveSaleReturn1.getId(), 102L, "3");
        ErpSaleReturnItemDO deletedItem = insertItem(approveSaleReturn1.getId(), 102L, "1000");
        saleReturnItemMapper.deleteById(deletedItem.getId());
        // mock 数据：其它销售订单的退货单，不参与汇总
        ErpSaleReturnDO otherSaleReturn = insertSaleReturn(11L, ErpAuditStatus.APPROVE);
        insertItem(otherSaleReturn.getId(), 101L, "100");
        // mock 数据：要删除的未审核退货单
        ErpSaleReturnDO saleReturn = insertSaleReturn(10L, ErpAuditStatus.PROCESS);
        ErpSaleReturnItemDO item = insertItem(saleReturn.getId(), 101L, "10000");

        // 调用
        saleReturnService.deleteSaleReturnList(Collections.singletonList(saleReturn.getId()));
        // 断言：退货单、退货项被删除
        assertNull(saleReturnMapper.selectById(saleReturn.getId()));
        assertNull(saleReturnItemMapper.selectById(item.getId()));
        // 断言：按剩下的退货单汇总后回写销售订单的退货数量；被删除的退货单和退货项、其它销售订单的退货单都不计入
        verify(saleOrderService).updateSaleOrderReturnCount(eq(10L), argThat(countMap -> countMap.size() == 2
                && new BigDecimal("3.5").compareTo(countMap.get(101L)) == 0
                && new BigDecimal("3").compareTo(countMap.get(102L)) == 0));
    }

    @Test
    public void testDeleteSaleReturnList_noRemain() {
        // mock 数据：销售订单 10 下只有一张未审核的退货单
        ErpSaleReturnDO saleReturn = insertSaleReturn(10L, ErpAuditStatus.PROCESS);
        insertItem(saleReturn.getId(), 101L, "2");

        // 调用
        saleReturnService.deleteSaleReturnList(Collections.singletonList(saleReturn.getId()));
        // 断言：没有剩下的退货单，回写的退货数量是空的
        verify(saleOrderService).updateSaleOrderReturnCount(10L, Collections.emptyMap());
    }

    private ErpSaleReturnDO insertSaleReturn(ErpAuditStatus status, String refundPrice) {
        ErpSaleReturnDO saleReturn = new ErpSaleReturnDO().setStatus(status.getStatus())
                .setTotalPrice(new BigDecimal("100")).setRefundPrice(new BigDecimal(refundPrice));
        saleReturnMapper.insert(saleReturn);
        return saleReturn;
    }

    private ErpSaleReturnDO insertSaleReturn(Long orderId, ErpAuditStatus status) {
        ErpSaleReturnDO saleReturn = new ErpSaleReturnDO().setOrderId(orderId).setStatus(status.getStatus());
        saleReturnMapper.insert(saleReturn);
        return saleReturn;
    }

    private ErpSaleReturnItemDO insertItem(Long saleReturnId, Long orderItemId, String count) {
        ErpSaleReturnItemDO item = new ErpSaleReturnItemDO().setReturnId(saleReturnId).setOrderItemId(orderItemId)
                .setCount(new BigDecimal(count));
        saleReturnItemMapper.insert(item);
        return item;
    }

    private List<Long> getPageIds(ErpSaleReturnPageReqVO reqVO) {
        PageResult<ErpSaleReturnDO> pageResult = saleReturnService.getSaleReturnPage(reqVO);
        return convertList(pageResult.getList(), ErpSaleReturnDO::getId);
    }

}
