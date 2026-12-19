package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.out.ErpStockOutSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.sale.ErpCustomerService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_COUNT_NEGATIVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link ErpStockOutServiceImpl} 的数据库单元测试类：审核经库存明细、库存两个 Service 落库，使用真实的 Mapper 与事务，核对中途失败的回滚，以及保存、审核对客户字段的实际写入
 *
 * 编排、金额计算等分支见 {@link ErpStockOutServiceImplTest}
 *
 * @author 芋道源码
 */
@Import({ErpStockOutServiceImpl.class, ErpStockRecordServiceImpl.class, ErpStockServiceImpl.class})
public class ErpStockOutServiceImplIntegrationTest extends BaseDbUnitTest {

    @Resource
    private ErpStockOutService stockOutService;

    @Resource
    private ErpStockOutMapper stockOutMapper;
    @Resource
    private ErpStockOutItemMapper stockOutItemMapper;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockRecordMapper stockRecordMapper;

    @MockitoBean
    private ErpNoRedisDAO noRedisDAO;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpWarehouseService warehouseService;
    @MockitoBean
    private ErpCustomerService customerService;

    @Test
    public void testUpdateStockOutStatus_approveStockNotEnoughRollback() {
        // mock 数据：仓库 2 里产品 1000 有 5 个
        ErpStockDO stock = new ErpStockDO().setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("5"));
        stockMapper.insert(stock);
        // mock 数据：未审核的出库单，同一仓库、同一产品的两条出库项各出 3 个
        // 出库项的查询没有排序，两条等量时不管先处理哪一条，都是第一条扣减成功、第二条库存不足
        ErpStockOutDO stockOut = new ErpStockOutDO().setNo("QCKD001").setStatus(ErpAuditStatus.PROCESS.getStatus());
        stockOutMapper.insert(stockOut);
        stockOutItemMapper.insertBatch(Arrays.asList(
                new ErpStockOutItemDO().setOutId(stockOut.getId()).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3")),
                new ErpStockOutItemDO().setOutId(stockOut.getId()).setWarehouseId(2L).setProductId(1000L)
                        .setCount(new BigDecimal("3"))));
        // mock 方法（库存不足的提示要用到产品、仓库的名字）
        when(productService.getProduct(1000L)).thenReturn(new ErpProductDO().setId(1000L).setName("苹果"));
        when(warehouseService.getWarehouse(2L)).thenReturn(new ErpWarehouseDO().setId(2L).setName("一号仓"));

        // 调用，并断言异常：提示里的现有库存是 2，说明第一条出库项已经扣减成功，失败发生在第二条
        assertServiceException(() -> stockOutService.updateStockOutStatus(stockOut.getId(), ErpAuditStatus.APPROVE.getStatus()),
                STOCK_COUNT_NEGATIVE, "苹果", "一号仓", new BigDecimal("2.000000"), new BigDecimal("-3.000000"));
        // 断言：出库单的状态回滚
        assertEquals(ErpAuditStatus.PROCESS.getStatus(), stockOutMapper.selectById(stockOut.getId()).getStatus());
        // 断言：第一条出库项已经扣掉的库存、已经写入的库存明细一起回滚
        assertEquals(0, new BigDecimal("5").compareTo(stockMapper.selectById(stock.getId()).getCount()));
        assertTrue(stockRecordMapper.selectList().isEmpty());
    }

    @Test
    public void testUpdateStockOut_clearCustomer() {
        // mock 数据：有客户的未审核出库单和一条出库项
        ErpStockOutDO stockOut = new ErpStockOutDO().setNo("QCKD001").setCustomerId(50L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus());
        stockOutMapper.insert(stockOut);
        ErpStockOutItemDO stockOutItem = new ErpStockOutItemDO().setOutId(stockOut.getId()).setWarehouseId(2L)
                .setProductId(1000L).setCount(new BigDecimal("3"));
        stockOutItemMapper.insert(stockOutItem);
        // mock 方法（产品）
        when(productService.validateProductList(Collections.singleton(1000L))).thenReturn(
                Collections.singletonList(new ErpProductDO().setId(1000L).setUnitId(7L)));

        // 调用：编辑时清空客户
        stockOutService.updateStockOut(new ErpStockOutSaveReqVO().setId(stockOut.getId())
                .setItems(Collections.singletonList(new ErpStockOutSaveReqVO.Item().setId(stockOutItem.getId())
                        .setWarehouseId(2L).setProductId(1000L).setCount(new BigDecimal("3")))));
        // 断言：出库单的客户已清空
        assertNull(stockOutMapper.selectById(stockOut.getId()).getCustomerId());
    }

    @Test
    public void testUpdateStockOutStatus_keepCustomer() {
        // mock 数据：仓库 2 里产品 1000 有 5 个
        stockMapper.insert(new ErpStockDO().setProductId(1000L).setWarehouseId(2L).setCount(new BigDecimal("5")));
        // mock 数据：有客户的未审核出库单，出库 3 个
        ErpStockOutDO stockOut = new ErpStockOutDO().setNo("QCKD001").setCustomerId(50L)
                .setStatus(ErpAuditStatus.PROCESS.getStatus());
        stockOutMapper.insert(stockOut);
        stockOutItemMapper.insert(new ErpStockOutItemDO().setOutId(stockOut.getId()).setWarehouseId(2L)
                .setProductId(1000L).setCount(new BigDecimal("3")));

        // 调用：审核
        stockOutService.updateStockOutStatus(stockOut.getId(), ErpAuditStatus.APPROVE.getStatus());
        // 断言：只改状态，客户保留
        ErpStockOutDO dbStockOut = stockOutMapper.selectById(stockOut.getId());
        assertEquals(ErpAuditStatus.APPROVE.getStatus(), dbStockOut.getStatus());
        assertEquals(50L, dbStockOut.getCustomerId());
    }

}
