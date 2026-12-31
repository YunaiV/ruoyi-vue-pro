package cn.iocoder.yudao.module.mes.service.qc.iqc;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.qc.iqc.vo.MesQcIqcSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qc.iqc.MesQcIqcDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qc.iqc.MesQcIqcMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.vendor.MesMdVendorService;
import cn.iocoder.yudao.module.mes.service.qc.defectrecord.MesQcDefectRecordService;
import cn.iocoder.yudao.module.mes.service.qc.template.MesQcTemplateItemService;
import cn.iocoder.yudao.module.mes.service.wm.arrivalnotice.MesWmArrivalNoticeService;
import cn.iocoder.yudao.module.mes.service.wm.outsourcereceipt.MesWmOutsourceReceiptService;
import cn.iocoder.yudao.module.mes.service.qc.indicatorresult.MesQcIndicatorResultService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalMatchers.cmpEq;
import static org.mockito.Mockito.*;

/**
 * {@link MesQcIqcServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesQcIqcServiceImpl.class)
public class MesQcIqcServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesQcIqcServiceImpl iqcService;

    @Resource
    private MesQcIqcMapper iqcMapper;

    @MockBean
    private MesWmArrivalNoticeService arrivalNoticeService;
    @MockBean
    private MesWmOutsourceReceiptService outsourceReceiptService;
    @MockBean
    private MesQcIqcLineService iqcLineService;
    @MockBean
    private MesQcDefectRecordService defectRecordService;
    @MockBean
    private MesMdVendorService vendorService;
    @MockBean
    private MesMdItemService itemService;
    @MockBean
    private MesQcTemplateItemService templateItemService;
    @MockBean
    private AdminUserApi adminUserApi;
    @MockBean
    private MesQcIndicatorResultService indicatorResultService;

    @Test
    public void testFinishIqc_writeBack_arrivalNotice() {
        // mock 数据：插入一条草稿状态的 IQC 单，来源为到货通知单
        Long sourceDocId = randomLongId();
        Long sourceLineId = randomLongId();
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1); // 非空，满足 finishIqc 的校验
            o.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
            o.setSourceDocId(sourceDocId);
            o.setSourceLineId(sourceLineId);
            o.setQualifiedQuantity(BigDecimal.valueOf(100));
            o.setUnqualifiedQuantity(BigDecimal.ZERO);
        });
        iqcMapper.insert(iqc);

        // 调用
        iqcService.finishIqc(iqc.getId());
        // 断言：验证状态更新为已完成
        MesQcIqcDO updatedIqc = iqcMapper.selectById(iqc.getId());
        assertEquals(MesQcStatusEnum.FINISHED.getStatus(), updatedIqc.getStatus());
        // 断言：验证回写到货通知单（数量按数值比较，不要求小数位数一致）
        verify(arrivalNoticeService).updateArrivalNoticeWhenIqcFinish(
                eq(sourceDocId), eq(sourceLineId), eq(iqc.getId()), cmpEq(BigDecimal.valueOf(100)));
        // 断言：不应该调用外协入库单的回写
        verify(outsourceReceiptService, never()).updateOutsourceReceiptWhenIqcFinish(
                anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test
    public void testFinishIqc_writeBack_outsourceReceipt() {
        // mock 数据：插入一条草稿状态的 IQC 单，来源为外协入库单
        Long sourceDocId = randomLongId();
        Long sourceLineId = randomLongId();
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(MesBizTypeConstants.WM_OUTSOURCE_RECPT);
            o.setSourceDocId(sourceDocId);
            o.setSourceLineId(sourceLineId);
            o.setQualifiedQuantity(BigDecimal.valueOf(80));
            o.setUnqualifiedQuantity(BigDecimal.valueOf(20));
        });
        iqcMapper.insert(iqc);

        // 调用
        iqcService.finishIqc(iqc.getId());
        // 断言：验证状态更新为已完成
        MesQcIqcDO updatedIqc = iqcMapper.selectById(iqc.getId());
        assertEquals(MesQcStatusEnum.FINISHED.getStatus(), updatedIqc.getStatus());
        // 断言：验证回写外协入库单（数量按数值比较，不要求小数位数一致）
        verify(outsourceReceiptService).updateOutsourceReceiptWhenIqcFinish(
                eq(sourceDocId), eq(sourceLineId), eq(iqc.getId()),
                cmpEq(BigDecimal.valueOf(80)), cmpEq(BigDecimal.valueOf(20)));
        // 断言：不应该调用到货通知单的回写
        verify(arrivalNoticeService, never()).updateArrivalNoticeWhenIqcFinish(
                anyLong(), anyLong(), anyLong(), any());
    }

    @Test
    public void testFinishIqc_writeBack_noSourceDoc() {
        // mock 数据：sourceDocType 为空，不需要回写
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(null);
            o.setSourceDocId(null);
            o.setSourceLineId(null);
        });
        iqcMapper.insert(iqc);

        // 调用
        iqcService.finishIqc(iqc.getId());
        // 断言：验证状态更新为已完成
        MesQcIqcDO updatedIqc = iqcMapper.selectById(iqc.getId());
        assertEquals(MesQcStatusEnum.FINISHED.getStatus(), updatedIqc.getStatus());
        // 断言：不应该调用任何回写
        verify(arrivalNoticeService, never()).updateArrivalNoticeWhenIqcFinish(
                anyLong(), anyLong(), anyLong(), any());
        verify(outsourceReceiptService, never()).updateOutsourceReceiptWhenIqcFinish(
                anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test
    public void testFinishIqc_writeBack_sourceDocTypeDirtyData() {
        // mock 数据：sourceDocType 非空但 sourceLineId 为空，应该抛异常
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
            o.setSourceDocId(randomLongId());
            o.setSourceLineId(null); // 脏数据
        });
        iqcMapper.insert(iqc);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> iqcService.finishIqc(iqc.getId()));
    }

    @Test
    public void testFinishIqc_writeBack_unknownSourceDocType() {
        // mock 数据：sourceDocType 无法识别
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(99999); // 无法识别的类型
            o.setSourceDocId(randomLongId());
            o.setSourceLineId(randomLongId());
        });
        iqcMapper.insert(iqc);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> iqcService.finishIqc(iqc.getId()));
    }

    @Test
    public void testFinishIqc_checkResultEmpty() {
        // mock 数据：checkResult 为空，应该报错
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(null); // 检测结论为空
            o.setSourceDocType(null);
        });
        iqcMapper.insert(iqc);

        // 调用，并断言异常（检测结论必填）
        assertServiceException(() -> iqcService.finishIqc(iqc.getId()), QC_IQC_CHECK_RESULT_EMPTY);
    }

    @Test
    public void testFinishIqc_notDraftStatus() {
        // mock 数据：已完成状态，不能再次完成
        MesQcIqcDO iqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.FINISHED.getStatus());
            o.setCheckResult(1);
        });
        iqcMapper.insert(iqc);

        // 调用，并断言异常（不是草稿状态）
        assertServiceException(() -> iqcService.finishIqc(iqc.getId()), QC_IQC_NOT_PREPARE);
    }

    @Test
    public void testCreateIqc_vendorDisabled() {
        // 准备参数
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setCode("IQC-TEST-001");
        reqVO.setVendorId(randomLongId());
        reqVO.setItemId(randomLongId());
        // mock 方法（供应商已停用）
        ServiceException disabledException = new ServiceException(1, "供应商已停用");
        when(vendorService.validateVendorExistsAndEnable(reqVO.getVendorId())).thenThrow(disabledException);

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> iqcService.createIqc(reqVO)));
        // 断言：未保存
        assertNull(iqcMapper.selectByCode(reqVO.getCode()));
    }

    @Test
    public void testCreateIqc_itemDisabled() {
        // 准备参数
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setCode("IQC-TEST-002");
        reqVO.setVendorId(randomLongId());
        reqVO.setItemId(randomLongId());
        // mock 方法（物料已停用）
        ServiceException disabledException = new ServiceException(1, "物料已停用");
        when(itemService.validateItemExistsAndEnable(reqVO.getItemId())).thenThrow(disabledException);

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> iqcService.createIqc(reqVO)));
        // 断言：未保存
        assertNull(iqcMapper.selectByCode(reqVO.getCode()));
    }

    @Test
    public void testUpdateIqc_vendorDisabledNotChanged() {
        // mock 数据（没有来源单据）
        MesQcIqcDO dbIqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(null);
            o.setSourceDocId(null);
            o.setSourceLineId(null);
        });
        iqcMapper.insert(dbIqc);
        // 准备参数（供应商不变，请求里的来源单据不生效）
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setId(dbIqc.getId());
        reqVO.setCode("IQC-TEST-003");
        reqVO.setVendorId(dbIqc.getVendorId());
        reqVO.setItemId(dbIqc.getItemId());
        reqVO.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
        // mock 方法（供应商已停用）
        ServiceException disabledException = new ServiceException(1, "供应商已停用");
        when(vendorService.validateVendorExistsAndEnable(reqVO.getVendorId())).thenThrow(disabledException);

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> iqcService.updateIqc(reqVO)));
        // 断言：未更新
        assertEquals(dbIqc.getCode(), iqcMapper.selectById(dbIqc.getId()).getCode());
    }

    @Test
    public void testValidateIqcSaveData_createFromSource() {
        // 准备参数
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setCode("IQC-TEST-004");
        reqVO.setVendorId(randomLongId());
        reqVO.setItemId(randomLongId());
        reqVO.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
        reqVO.setSourceDocId(randomLongId());
        reqVO.setSourceLineId(randomLongId());

        // 调用
        iqcService.validateIqcSaveData(reqVO, null);
        // 断言：来源单据带入的供应商、物料只校验存在
        verify(vendorService).validateVendorExists(reqVO.getVendorId());
        verify(vendorService, never()).validateVendorExistsAndEnable(any());
        verify(itemService).validateItemExists(reqVO.getItemId());
        verify(itemService, never()).validateItemExistsAndEnable(any());
    }

    @Test
    public void testUpdateIqc_fromSource() {
        // mock 数据（来源为到货通知单）
        MesQcIqcDO dbIqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
        });
        iqcMapper.insert(dbIqc);
        // 准备参数
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setId(dbIqc.getId());
        reqVO.setCode("IQC-TEST-005");
        reqVO.setVendorId(dbIqc.getVendorId());
        reqVO.setItemId(dbIqc.getItemId());
        reqVO.setQualifiedQuantity(BigDecimal.TEN);
        reqVO.setUnqualifiedQuantity(BigDecimal.ZERO);

        // 调用
        iqcService.updateIqc(reqVO);
        // 断言：更新成功
        assertEquals(reqVO.getCode(), iqcMapper.selectById(dbIqc.getId()).getCode());
        // 断言：来源单据带入的供应商、物料只校验存在
        verify(vendorService).validateVendorExists(reqVO.getVendorId());
        verify(vendorService, never()).validateVendorExistsAndEnable(any());
        verify(itemService).validateItemExists(reqVO.getItemId());
        verify(itemService, never()).validateItemExistsAndEnable(any());
    }

    @Test
    public void testUpdateIqc_fromSource_changeToDisabledVendor() {
        // mock 数据（来源为到货通知单）
        MesQcIqcDO dbIqc = randomPojo(MesQcIqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(MesBizTypeConstants.WM_ARRIVAL_NOTICE);
            o.setVendorId(1L);
        });
        iqcMapper.insert(dbIqc);
        // 准备参数（改选供应商）
        MesQcIqcSaveReqVO reqVO = new MesQcIqcSaveReqVO();
        reqVO.setId(dbIqc.getId());
        reqVO.setCode("IQC-TEST-006");
        reqVO.setVendorId(2L);
        reqVO.setItemId(dbIqc.getItemId());
        // mock 方法（供应商已停用）
        ServiceException disabledException = new ServiceException(1, "供应商已停用");
        when(vendorService.validateVendorExistsAndEnable(reqVO.getVendorId())).thenThrow(disabledException);

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> iqcService.updateIqc(reqVO)));
        // 断言：未更新
        assertEquals(dbIqc.getVendorId(), iqcMapper.selectById(dbIqc.getId()).getVendorId());
    }

    @Test
    public void testGetIqc_success() {
        // mock 数据
        MesQcIqcDO dbIqc = randomPojo(MesQcIqcDO.class);
        iqcMapper.insert(dbIqc);
        // 准备参数
        Long id = dbIqc.getId();

        // 调用
        MesQcIqcDO iqc = iqcService.getIqc(id);
        // 断言
        assertEquals(id, iqc.getId());
        assertEquals(dbIqc.getCode(), iqc.getCode());
    }

    @Test
    public void testGetIqc_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用
        MesQcIqcDO iqc = iqcService.getIqc(id);
        // 断言
        assertNull(iqc);
    }

}
