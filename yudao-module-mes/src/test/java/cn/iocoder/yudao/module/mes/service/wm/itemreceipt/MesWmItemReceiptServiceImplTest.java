package cn.iocoder.yudao.module.mes.service.wm.itemreceipt;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.itemreceipt.MesWmItemReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.itemreceipt.MesWmItemReceiptDetailDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.itemreceipt.MesWmItemReceiptMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmItemReceiptStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransactionTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.vendor.MesMdVendorService;
import cn.iocoder.yudao.module.mes.service.qc.iqc.MesQcIqcService;
import cn.iocoder.yudao.module.mes.service.wm.arrivalnotice.MesWmArrivalNoticeService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.MesWmTransactionService;
import cn.iocoder.yudao.module.mes.service.wm.transaction.bo.MesWmTransactionSaveReqBO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_ITEM_RECEIPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_ITEM_RECEIPT_STATUS_ERROR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link MesWmItemReceiptServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesWmItemReceiptServiceImpl.class)
public class MesWmItemReceiptServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmItemReceiptServiceImpl itemReceiptService;

    @Resource
    private MesWmItemReceiptMapper itemReceiptMapper;

    @MockBean
    private MesWmItemReceiptLineService itemReceiptLineService;
    @MockBean
    private MesWmItemReceiptDetailService itemReceiptDetailService;
    @MockBean
    private MesWmArrivalNoticeService arrivalNoticeService;
    @MockBean
    private MesMdVendorService vendorService;
    @MockBean
    private MesQcIqcService iqcService;
    @MockBean
    private MesWmTransactionService wmTransactionService;

    @Test
    public void testFinishItemReceipt_success_withNoticeId() {
        // mock 数据：插入一条待入库状态的入库单（有关联到货通知单）
        Long noticeId = randomLongId();
        MesWmItemReceiptDO receipt = randomPojo(MesWmItemReceiptDO.class, o -> {
            o.setStatus(MesWmItemReceiptStatusEnum.APPROVED.getStatus());
            o.setNoticeId(noticeId);
        });
        itemReceiptMapper.insert(receipt);
        Long receiptId = receipt.getId();
        // mock 方法（明细列表）
        MesWmItemReceiptDetailDO detail1 = randomPojo(MesWmItemReceiptDetailDO.class, o -> {
            o.setReceiptId(receiptId);
            o.setQuantity(BigDecimal.valueOf(100));
        });
        MesWmItemReceiptDetailDO detail2 = randomPojo(MesWmItemReceiptDetailDO.class, o -> {
            o.setReceiptId(receiptId);
            o.setQuantity(BigDecimal.valueOf(50));
        });
        when(itemReceiptDetailService.getItemReceiptDetailListByReceiptId(eq(receiptId)))
                .thenReturn(Arrays.asList(detail1, detail2));

        // 调用
        itemReceiptService.finishItemReceipt(receiptId);
        // 断言：1：状态更新为已完成
        MesWmItemReceiptDO updated = itemReceiptMapper.selectById(receiptId);
        assertEquals(MesWmItemReceiptStatusEnum.FINISHED.getStatus(), updated.getStatus());
        // 断言 2：库存事务被创建（2 条明细，按业务行匹配，不要求顺序）
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> captor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(captor.capture());
        List<MesWmTransactionSaveReqBO> transactions = captor.getValue();
        assertEquals(2, transactions.size());
        Map<Long, MesWmTransactionSaveReqBO> transactionMap = convertMap(
                transactions, MesWmTransactionSaveReqBO::getBizLineId);
        for (MesWmItemReceiptDetailDO detail : Arrays.asList(detail1, detail2)) {
            MesWmTransactionSaveReqBO transaction = transactionMap.get(detail.getLineId());
            assertNotNull(transaction);
            assertEquals(MesWmTransactionTypeEnum.IN.getType(), transaction.getType());
            assertEquals(MesBizTypeConstants.WM_ITEM_RECEIPT_IN, transaction.getBizType());
            assertEquals(receiptId, transaction.getBizId());
            assertEquals(receipt.getCode(), transaction.getBizCode());
            assertEquals(detail.getItemId(), transaction.getItemId());
            assertEquals(0, detail.getQuantity().compareTo(transaction.getQuantity()));
            assertEquals(detail.getBatchId(), transaction.getBatchId());
            assertEquals(detail.getWarehouseId(), transaction.getWarehouseId());
            assertEquals(detail.getLocationId(), transaction.getLocationId());
            assertEquals(detail.getAreaId(), transaction.getAreaId());
            assertEquals(receipt.getVendorId(), transaction.getVendorId());
            assertEquals(updated.getReceiptDate(), transaction.getReceiptTime());
        }
        // 断言 3：到货通知单被完成
        verify(arrivalNoticeService).finishArrivalNotice(eq(noticeId));
    }

    @Test
    public void testFinishItemReceipt_success_withoutNoticeId() {
        // mock 数据：插入一条待入库状态的入库单（无关联到货通知单）
        MesWmItemReceiptDO receipt = randomPojo(MesWmItemReceiptDO.class, o -> {
            o.setStatus(MesWmItemReceiptStatusEnum.APPROVED.getStatus());
            o.setNoticeId(null); // 无到货通知单
        });
        itemReceiptMapper.insert(receipt);
        Long receiptId = receipt.getId();
        // mock 方法（空明细）
        when(itemReceiptDetailService.getItemReceiptDetailListByReceiptId(eq(receiptId)))
                .thenReturn(Collections.emptyList());

        // 调用
        itemReceiptService.finishItemReceipt(receiptId);
        // 断言：1：状态更新为已完成
        MesWmItemReceiptDO updated = itemReceiptMapper.selectById(receiptId);
        assertEquals(MesWmItemReceiptStatusEnum.FINISHED.getStatus(), updated.getStatus());
        // 断言 2：库存事务仍被调用（空列表）
        ArgumentCaptor<List<MesWmTransactionSaveReqBO>> captor = ArgumentCaptor.forClass(List.class);
        verify(wmTransactionService).createTransactionList(captor.capture());
        assertTrue(captor.getValue().isEmpty());
        // 断言 3：到货通知单完成方法不被调用
        verify(arrivalNoticeService, never()).finishArrivalNotice(any());
    }

    @Test
    public void testFinishItemReceipt_notExists() {
        // 准备参数
        Long receiptId = randomLongId();

        // 调用，并断言异常
        assertServiceException(
                () -> itemReceiptService.finishItemReceipt(receiptId),
                WM_ITEM_RECEIPT_NOT_EXISTS);
    }

    @Test
    public void testFinishItemReceipt_statusNotApproved() {
        // mock 数据：插入一条草稿状态
        MesWmItemReceiptDO receipt = randomPojo(MesWmItemReceiptDO.class, o -> {
            o.setStatus(MesWmItemReceiptStatusEnum.PREPARE.getStatus());
        });
        itemReceiptMapper.insert(receipt);

        // 调用，并断言异常
        assertServiceException(
                () -> itemReceiptService.finishItemReceipt(receipt.getId()),
                WM_ITEM_RECEIPT_STATUS_ERROR);
    }

    @Test
    public void testFinishItemReceipt_statusAlreadyFinished() {
        // mock 数据：插入一条已完成状态
        MesWmItemReceiptDO receipt = randomPojo(MesWmItemReceiptDO.class, o -> {
            o.setStatus(MesWmItemReceiptStatusEnum.FINISHED.getStatus());
        });
        itemReceiptMapper.insert(receipt);

        // 调用，并断言异常
        assertServiceException(
                () -> itemReceiptService.finishItemReceipt(receipt.getId()),
                WM_ITEM_RECEIPT_STATUS_ERROR);
    }

}
