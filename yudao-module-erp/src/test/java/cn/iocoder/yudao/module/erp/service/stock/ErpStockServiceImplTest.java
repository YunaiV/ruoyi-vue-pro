package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_COUNT_NEGATIVE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_COUNT_NEGATIVE2;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

/**
 * {@link ErpStockServiceImpl} 的单元测试类：使用真实的 Mapper，核对库存的汇总、原子增减和不被扣成负数
 *
 * @author 芋道源码
 */
@Import(ErpStockServiceImpl.class)
public class ErpStockServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ErpStockServiceImpl stockService;

    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private ErpProductService productService;
    @MockitoBean
    private ErpWarehouseService warehouseService;

    @Test
    public void testGetStockCount() {
        // mock 数据：产品 1000 分布在两个仓库，合计的有效位数超过 double 的精度
        insertStock(1000L, 1L, "123456789012345678.000001");
        insertStock(1000L, 2L, "0.000002");
        // mock 数据：其它产品、已删除的库存，不计入
        insertStock(2000L, 1L, "100");
        ErpStockDO deletedStock = insertStock(1000L, 3L, "1000");
        stockMapper.deleteById(deletedStock.getId());

        // 调用
        BigDecimal count = stockService.getStockCount(1000L);
        // 断言
        assertEquals(0, new BigDecimal("123456789012345678.000003").compareTo(count));
    }

    @Test
    public void testGetStockCount_noStock() {
        // 调用
        BigDecimal count = stockService.getStockCount(1000L);
        // 断言：没有库存记录时是 0，不是空
        assertNotNull(count);
        assertEquals(0, BigDecimal.ZERO.compareTo(count));
    }

    @Test
    public void testUpdateStockCountIncr_increase() {
        // mock 数据：产品 1000 在仓库 2、仓库 3 各有 10 个
        ErpStockDO stock = insertStock(1000L, 2L, "10");
        ErpStockDO otherStock = insertStock(1000L, 3L, "10");

        // 调用
        BigDecimal totalCount = stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("2.5"));
        // 断言：返回变更后的库存；只增加指定仓库的库存，不新建库存记录
        assertEquals(0, new BigDecimal("12.5").compareTo(totalCount));
        assertCountEquals("12.5", stock.getId());
        assertCountEquals("10", otherStock.getId());
        assertEquals(2L, stockMapper.selectCount());
    }

    @Test
    public void testUpdateStockCountIncr_decreaseToZero() {
        // mock 数据
        ErpStockDO stock = insertStock(1000L, 2L, "10");

        // 调用：扣减数量等于现有库存
        BigDecimal totalCount = stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("-10"));
        // 断言：正好扣到 0
        assertEquals(0, BigDecimal.ZERO.compareTo(totalCount));
        assertCountEquals("0", stock.getId());
    }

    @Test
    public void testUpdateStockCountIncr_stockNotExists() {
        // 调用
        BigDecimal totalCount = stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("3"));
        // 断言：先新建库存记录，再增加
        assertEquals(0, new BigDecimal("3").compareTo(totalCount));
        ErpStockDO stock = stockMapper.selectByProductIdAndWarehouseId(1000L, 2L);
        assertNotNull(stock);
        assertEquals(0, new BigDecimal("3").compareTo(stock.getCount()));
    }

    @Test
    public void testUpdateStockCountIncr_negative() {
        // mock 数据
        ErpStockDO stock = insertStock(1000L, 2L, "3");
        // mock 方法（库存不足的提示要用到产品、仓库的名字）
        when(productService.getProduct(1000L)).thenReturn(new ErpProductDO().setId(1000L).setName("苹果"));
        when(warehouseService.getWarehouse(2L)).thenReturn(new ErpWarehouseDO().setId(2L).setName("一号仓"));

        // 调用，并断言异常：扣减数量大于现有库存
        assertServiceException(() -> stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("-3.01")),
                STOCK_COUNT_NEGATIVE, "苹果", "一号仓", new BigDecimal("3.000000"), new BigDecimal("-3.01"));
        // 断言：库存不变
        assertCountEquals("3", stock.getId());
    }

    @Test
    public void testUpdateStockCountIncr_updateFail() {
        // mock 数据
        ErpStockDO stock = insertStock(1000L, 2L, "10");
        // mock 方法（库存不足的提示要用到产品、仓库的名字）
        when(productService.getProduct(1000L)).thenReturn(new ErpProductDO().setId(1000L).setName("苹果"));
        when(warehouseService.getWarehouse(2L)).thenReturn(new ErpWarehouseDO().setId(2L).setName("一号仓"));
        // 准备参数：本请求的事务，以及模拟另一个请求的独立事务
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        TransactionTemplate otherTransactionTemplate = new TransactionTemplate(transactionManager);
        otherTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // 调用，并断言异常：本事务先读到库存 10；另一个请求随后扣掉 6 并提交；本事务再扣 6 时仍按之前读到的 10 判断够扣，
        // 要靠更新语句里「现有库存不小于扣减数量」的条件拦住
        assertServiceException(() -> transactionTemplate.executeWithoutResult(status -> {
            stockService.getStock(1000L, 2L);
            otherTransactionTemplate.executeWithoutResult(otherStatus ->
                    stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("-6")));
            stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("-6"));
        }), STOCK_COUNT_NEGATIVE2, "苹果", "一号仓");
        // 断言：库存只被另一个请求扣了一次，没有被扣成负数
        assertCountEquals("4", stock.getId());
    }

    private ErpStockDO insertStock(Long productId, Long warehouseId, String count) {
        ErpStockDO stock = new ErpStockDO().setProductId(productId).setWarehouseId(warehouseId)
                .setCount(new BigDecimal(count));
        stockMapper.insert(stock);
        return stock;
    }

    private void assertCountEquals(String expected, Long id) {
        assertEquals(0, new BigDecimal(expected).compareTo(stockMapper.selectById(id).getCount()));
    }

}
