package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockRecordCreateReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpStockRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpStockRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpStockRecordServiceImpl stockRecordService;

    @Mock
    private ErpStockRecordMapper stockRecordMapper;
    @Mock
    private ErpStockService stockService;

    @Test
    public void testCreateStockRecord() {
        // 准备参数
        ErpStockRecordCreateReqBO reqBO = new ErpStockRecordCreateReqBO(1000L, 2L, new BigDecimal("-3"),
                ErpStockRecordBizTypeEnum.SALE_OUT.getType(), 1L, 11L, "XSCK001");
        // mock 方法（库存变更后的结存数量）
        when(stockService.updateStockCountIncr(1000L, 2L, new BigDecimal("-3"))).thenReturn(new BigDecimal("7"));

        // 调用
        stockRecordService.createStockRecord(reqBO);
        // 断言：库存明细记录本次数量、结存数量和来源单据
        ArgumentCaptor<ErpStockRecordDO> recordCaptor = ArgumentCaptor.forClass(ErpStockRecordDO.class);
        verify(stockRecordMapper).insert(recordCaptor.capture());
        ErpStockRecordDO stockRecord = recordCaptor.getValue();
        assertEquals(1000L, stockRecord.getProductId());
        assertEquals(2L, stockRecord.getWarehouseId());
        assertEquals(new BigDecimal("-3"), stockRecord.getCount());
        assertEquals(new BigDecimal("7"), stockRecord.getTotalCount());
        assertEquals(ErpStockRecordBizTypeEnum.SALE_OUT.getType(), stockRecord.getBizType());
        assertEquals(1L, stockRecord.getBizId());
        assertEquals(11L, stockRecord.getBizItemId());
        assertEquals("XSCK001", stockRecord.getBizNo());
    }

}
