package cn.iocoder.yudao.module.erp.service.sale;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.sale.vo.order.ErpSaleOrderPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sale.ErpSaleOrderMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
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

/**
 * {@link ErpSaleOrderServiceImpl} 的数据库单元测试类：使用真实的 Mapper，核对分页的出库状态、退货状态、可出库、可退货筛选，以及按订单项连表后的去重
 *
 * 编排、金额计算等分支见 {@link ErpSaleOrderServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpSaleOrderServiceImpl.class, ErpNoRedisDAO.class, MybatisPlusJoinAutoConfiguration.class})
public class ErpSaleOrderServiceImplIntegrationTest extends BaseDbAndRedisUnitTest {

    @Resource
    private ErpSaleOrderService saleOrderService;

    @Resource
    private ErpSaleOrderMapper saleOrderMapper;
    @Resource
    private ErpSaleOrderItemMapper saleOrderItemMapper;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpCustomerService customerService;
    @MockitoBean
    private ErpAccountService accountService;

    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testGetSaleOrderPage_outStatus() {
        // mock 数据：订单数量都是 10，分别是未出库、部分出库、全部出库
        ErpSaleOrderDO noneOrder = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        ErpSaleOrderDO partOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "0");
        ErpSaleOrderDO allOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "0");

        // 调用：分别按未出库、部分出库、全部出库筛选
        List<Long> noneIds = getPageIds(
                new ErpSaleOrderPageReqVO().setOutStatus(ErpSaleOrderPageReqVO.OUT_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpSaleOrderPageReqVO().setOutStatus(ErpSaleOrderPageReqVO.OUT_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpSaleOrderPageReqVO().setOutStatus(ErpSaleOrderPageReqVO.OUT_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneOrder.getId()), noneIds);
        assertEquals(Collections.singletonList(partOrder.getId()), partIds);
        assertEquals(Collections.singletonList(allOrder.getId()), allIds);
    }

    @Test
    public void testGetSaleOrderPage_returnStatus() {
        // mock 数据：订单数量都是 10，分别是未退货、部分退货、全部退货
        ErpSaleOrderDO noneOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "0");
        ErpSaleOrderDO partOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "4");
        ErpSaleOrderDO allOrder = insertOrder(ErpAuditStatus.APPROVE, "10", "10");

        // 调用：分别按未退货、部分退货、全部退货筛选
        List<Long> noneIds = getPageIds(
                new ErpSaleOrderPageReqVO().setReturnStatus(ErpSaleOrderPageReqVO.RETURN_STATUS_NONE));
        List<Long> partIds = getPageIds(
                new ErpSaleOrderPageReqVO().setReturnStatus(ErpSaleOrderPageReqVO.RETURN_STATUS_PART));
        List<Long> allIds = getPageIds(
                new ErpSaleOrderPageReqVO().setReturnStatus(ErpSaleOrderPageReqVO.RETURN_STATUS_ALL));
        // 断言
        assertEquals(Collections.singletonList(noneOrder.getId()), noneIds);
        assertEquals(Collections.singletonList(partOrder.getId()), partIds);
        assertEquals(Collections.singletonList(allOrder.getId()), allIds);
    }

    @Test
    public void testGetSaleOrderPage_outEnable() {
        // mock 数据：已审核且未全部出库的订单可出库
        ErpSaleOrderDO enableOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "0");
        // mock 数据：未审核、已全部出库的订单不可出库
        insertOrder(ErpAuditStatus.PROCESS, "4", "0");
        insertOrder(ErpAuditStatus.APPROVE, "10", "0");

        // 调用
        List<Long> ids = getPageIds(new ErpSaleOrderPageReqVO().setOutEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableOrder.getId()), ids);
    }

    @Test
    public void testGetSaleOrderPage_returnEnable() {
        // mock 数据：已审核且退货数量小于出库数量的订单可退货
        ErpSaleOrderDO enableOrder = insertOrder(ErpAuditStatus.APPROVE, "4", "3");
        // mock 数据：未审核、没有出库、出库已全部退货的订单不可退货
        insertOrder(ErpAuditStatus.PROCESS, "4", "3");
        insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        insertOrder(ErpAuditStatus.APPROVE, "4", "4");

        // 调用
        List<Long> ids = getPageIds(new ErpSaleOrderPageReqVO().setReturnEnable(true));
        // 断言
        assertEquals(Collections.singletonList(enableOrder.getId()), ids);
    }

    @Test
    public void testGetSaleOrderPage_productId() {
        // mock 数据：订单 1 有两个产品 100 的订单项，订单 2 没有产品 100
        ErpSaleOrderDO order = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        ErpSaleOrderDO otherOrder = insertOrder(ErpAuditStatus.APPROVE, "0", "0");
        saleOrderItemMapper.insertBatch(Arrays.asList(
                new ErpSaleOrderItemDO().setOrderId(order.getId()).setProductId(100L),
                new ErpSaleOrderItemDO().setOrderId(order.getId()).setProductId(100L),
                new ErpSaleOrderItemDO().setOrderId(otherOrder.getId()).setProductId(200L)));

        // 调用
        PageResult<ErpSaleOrderDO> pageResult = saleOrderService.getSaleOrderPage(
                new ErpSaleOrderPageReqVO().setProductId(100L));
        // 断言：同一订单命中多个订单项时，列表和总数都只算一次
        assertEquals(Collections.singletonList(order.getId()),
                convertList(pageResult.getList(), ErpSaleOrderDO::getId));
        assertEquals(1L, pageResult.getTotal());
    }

    private ErpSaleOrderDO insertOrder(ErpAuditStatus status, String outCount, String returnCount) {
        ErpSaleOrderDO order = new ErpSaleOrderDO().setStatus(status.getStatus())
                .setTotalCount(new BigDecimal("10")).setOutCount(new BigDecimal(outCount))
                .setReturnCount(new BigDecimal(returnCount));
        saleOrderMapper.insert(order);
        return order;
    }

    private List<Long> getPageIds(ErpSaleOrderPageReqVO reqVO) {
        PageResult<ErpSaleOrderDO> pageResult = saleOrderService.getSaleOrderPage(reqVO);
        return convertList(pageResult.getList(), ErpSaleOrderDO::getId);
    }

}
