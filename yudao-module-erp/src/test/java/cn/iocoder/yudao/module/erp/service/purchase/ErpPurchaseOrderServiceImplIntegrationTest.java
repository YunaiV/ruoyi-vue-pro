package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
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

/**
 * {@link ErpPurchaseOrderServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页的入库状态、退货状态、可入库、可退货筛选，以及按订单项连表后的去重
 *
 * 编排、金额计算等分支见 {@link ErpPurchaseOrderServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpPurchaseOrderServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpPurchaseOrderServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpPurchaseOrderService purchaseOrderService;

    @Resource
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Resource
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpSupplierService supplierService;
    @MockitoBean
    private ErpAccountService accountService;

    @Test
    public void testGetPurchaseOrderPage_inStatus() {
        // mock 数据：订单数量都是 10，分别是未入库、部分入库、全部入库
        ErpPurchaseOrderDO noneOrder = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        ErpPurchaseOrderDO partOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "0");
        ErpPurchaseOrderDO allOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "0");

        // 调用：分别按未入库、部分入库、全部入库筛选
        List<Long> noneIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setInStatus(ErpPurchaseOrderPageReqVO.IN_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setInStatus(ErpPurchaseOrderPageReqVO.IN_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setInStatus(ErpPurchaseOrderPageReqVO.IN_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneOrder.getId()), noneIds);
        assertEquals(Collections.singletonList(partOrder.getId()), partIds);
        assertEquals(Collections.singletonList(allOrder.getId()), allIds);
    }

    @Test
    public void testGetPurchaseOrderPage_returnStatus() {
        // mock 数据：订单数量都是 10，分别是未退货、部分退货、全部退货
        ErpPurchaseOrderDO noneOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "0");
        ErpPurchaseOrderDO partOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "4");
        ErpPurchaseOrderDO allOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "10");

        // 调用：分别按未退货、部分退货、全部退货筛选
        List<Long> noneIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setReturnStatus(ErpPurchaseOrderPageReqVO.RETURN_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setReturnStatus(ErpPurchaseOrderPageReqVO.RETURN_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpPurchaseOrderPageReqVO().setReturnStatus(ErpPurchaseOrderPageReqVO.RETURN_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneOrder.getId()), noneIds);
        assertEquals(Collections.singletonList(partOrder.getId()), partIds);
        assertEquals(Collections.singletonList(allOrder.getId()), allIds);
    }

    @Test
    public void testGetPurchaseOrderPage_inEnable() {
        // mock 数据：已审核且未全部入库的订单可入库
        ErpPurchaseOrderDO enableOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "0");
        // mock 数据：未审核、已全部入库的订单不可入库
        insertOrder(ErpAuditStatus.PROCESS, "4", "0");
        insertOrder(ErpAuditStatus.APPROVE, "10", "0");

        // 调用
        List<Long> ids = getPageIds(new ErpPurchaseOrderPageReqVO().setInEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableOrder.getId()), ids);
    }

    @Test
    public void testGetPurchaseOrderPage_returnEnable() {
        // mock 数据：已审核且退货数量小于入库数量的订单可退货
        ErpPurchaseOrderDO enableOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "3");
        // mock 数据：未审核、没有入库、入库已全部退货的订单不可退货
        insertOrder(ErpAuditStatus.PROCESS, "4", "3");
        insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        insertOrder(ErpAuditStatus.APPROVE, "4", "4");

        // 调用
        List<Long> ids = getPageIds(new ErpPurchaseOrderPageReqVO().setReturnEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableOrder.getId()), ids);
    }

    @Test
    public void testGetPurchaseOrderPage_productId() {
        // mock 数据：订单 1 有两个产品 100 的订单项，订单 2 没有产品 100
        ErpPurchaseOrderDO order = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        ErpPurchaseOrderDO otherOrder = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        purchaseOrderItemMapper.insertBatch(Arrays.asList(
                new ErpPurchaseOrderItemDO().setOrderId(order.getId()).setProductId(100L),
                new ErpPurchaseOrderItemDO().setOrderId(order.getId()).setProductId(100L),
                new ErpPurchaseOrderItemDO().setOrderId(otherOrder.getId()).setProductId(200L)));

        // 调用
        PageResult<ErpPurchaseOrderDO> pageResult = purchaseOrderService.getPurchaseOrderPage(
                new ErpPurchaseOrderPageReqVO().setProductId(100L));
        // 断言：同一订单命中多个订单项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(order.getId()),
                convertList(pageResult.getList(), ErpPurchaseOrderDO::getId));
        assertEquals(1L, pageResult.getTotal());
    }

    private ErpPurchaseOrderDO insertOrder(ErpAuditStatus status, String inCount, String returnCount) {
        ErpPurchaseOrderDO order = new ErpPurchaseOrderDO().setStatus(status.getStatus())
                .setTotalCount(new BigDecimal("10")).setInCount(new BigDecimal(inCount))
                .setReturnCount(new BigDecimal(returnCount));
        purchaseOrderMapper.insert(order);
        return order;
    }

    private List<Long> getPageIds(ErpPurchaseOrderPageReqVO reqVO) {
        PageResult<ErpPurchaseOrderDO> pageResult = purchaseOrderService.getPurchaseOrderPage(reqVO);
        return convertList(pageResult.getList(), ErpPurchaseOrderDO::getId);
    }

}
