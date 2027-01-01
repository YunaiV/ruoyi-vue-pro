package cn.iocoder.yudao.module.mes.service.qc.oqc;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.qc.oqc.vo.MesQcOqcSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qc.oqc.MesQcOqcDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qc.oqc.MesQcOqcMapper;
import cn.iocoder.yudao.module.mes.enums.MesBizTypeConstants;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.client.MesMdClientService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.qc.defectrecord.MesQcDefectRecordService;
import cn.iocoder.yudao.module.mes.service.qc.template.MesQcTemplateItemService;
import cn.iocoder.yudao.module.mes.service.wm.productsales.MesWmProductSalesLineService;
import cn.iocoder.yudao.module.mes.service.wm.productsales.MesWmProductSalesService;
import cn.iocoder.yudao.module.mes.service.qc.indicatorresult.MesQcIndicatorResultService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link MesQcOqcServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesQcOqcServiceImpl.class)
public class MesQcOqcServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesQcOqcServiceImpl oqcService;

    @Resource
    private MesQcOqcMapper oqcMapper;

    @MockitoBean
    private MesWmProductSalesLineService productSalesLineService;
    @MockitoBean
    private MesWmProductSalesService productSalesService;
    @MockitoBean
    private MesQcOqcLineService oqcLineService;
    @MockitoBean
    private MesMdClientService clientService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesQcTemplateItemService templateItemService;
    @MockitoBean
    private MesQcDefectRecordService defectRecordService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private MesQcIndicatorResultService indicatorResultService;

    @Test
    public void testFinishOqc_writeBack_productSales() {
        // mock 数据：插入一条草稿状态的 OQC 单，来源为销售出库单
        Long sourceLineId = randomLongId();
        Integer checkResult = 1;
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
            o.setSourceLineId(sourceLineId);
            o.setCheckResult(checkResult);
        });
        oqcMapper.insert(oqc);

        // 调用
        oqcService.finishOqc(oqc.getId());
        // 断言：验证状态更新为已完成
        MesQcOqcDO updatedOqc = oqcMapper.selectById(oqc.getId());
        assertEquals(MesQcStatusEnum.FINISHED.getStatus(), updatedOqc.getStatus());
        // 断言：验证回写销售出库单行
        verify(productSalesLineService).updateProductSalesLineWhenOqcFinish(
                eq(sourceLineId), eq(oqc.getId()), eq(checkResult));
    }

    @Test
    public void testFinishOqc_writeBack_noSourceDoc() {
        // mock 数据：sourceDocType 为空，不需要回写
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(null);
            o.setSourceLineId(null);
        });
        oqcMapper.insert(oqc);

        // 调用
        oqcService.finishOqc(oqc.getId());
        // 断言：验证状态更新为已完成
        MesQcOqcDO updatedOqc = oqcMapper.selectById(oqc.getId());
        assertEquals(MesQcStatusEnum.FINISHED.getStatus(), updatedOqc.getStatus());
        // 断言：不应该调用任何回写
        verify(productSalesLineService, never()).updateProductSalesLineWhenOqcFinish(
                anyLong(), anyLong(), anyInt());
    }

    @Test
    public void testFinishOqc_writeBack_sourceDocTypeDirtyData() {
        // mock 数据：sourceDocType 非空但 sourceLineId 为空，应该抛异常
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
            o.setSourceLineId(null); // 脏数据
        });
        oqcMapper.insert(oqc);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> oqcService.finishOqc(oqc.getId()));
    }

    @Test
    public void testFinishOqc_writeBack_unknownSourceDocType() {
        // mock 数据：sourceDocType 无法识别
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(1);
            o.setSourceDocType(99999); // 无法识别的类型
            o.setSourceLineId(randomLongId());
        });
        oqcMapper.insert(oqc);

        // 调用，并断言异常
        assertThrows(IllegalArgumentException.class, () -> oqcService.finishOqc(oqc.getId()));
    }

    @Test
    public void testFinishOqc_notExists() {
        // 准备参数
        Long oqcId = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> oqcService.finishOqc(oqcId), QC_OQC_NOT_EXISTS);
    }

    @Test
    public void testFinishOqc_statusNotDraft() {
        // mock 数据：状态为已完成
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.FINISHED.getStatus());
        });
        oqcMapper.insert(oqc);

        // 调用，并断言异常
        assertServiceException(() -> oqcService.finishOqc(oqc.getId()), QC_OQC_NOT_PREPARE);
    }

    @Test
    public void testFinishOqc_checkResultEmpty() {
        // mock 数据：checkResult 为空，应该报错
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setCheckResult(null); // 检测结论为空
            o.setSourceDocType(null);
        });
        oqcMapper.insert(oqc);

        // 调用，并断言异常（检测结论必填）
        assertServiceException(() -> oqcService.finishOqc(oqc.getId()), QC_OQC_CHECK_RESULT_EMPTY);
    }

    @Test
    public void testDeleteOqc_success() {
        // mock 数据：草稿状态
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
        });
        oqcMapper.insert(oqc);

        // 调用
        oqcService.deleteOqc(oqc.getId());
        // 断言：已删除
        assertNull(oqcMapper.selectById(oqc.getId()));
    }

    @Test
    public void testDeleteOqc_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> oqcService.deleteOqc(randomLongId()), QC_OQC_NOT_EXISTS);
    }

    @Test
    public void testDeleteOqc_statusNotDraft() {
        // mock 数据：状态为已完成
        MesQcOqcDO oqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.FINISHED.getStatus());
        });
        oqcMapper.insert(oqc);

        // 调用，并断言异常
        assertServiceException(() -> oqcService.deleteOqc(oqc.getId()), QC_OQC_NOT_PREPARE);
    }

    @Test
    public void testCreateOqc_clientDisabled() {
        // 准备参数
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setCode("OQC-TEST-001");
        reqVO.setClientId(randomLongId());
        reqVO.setItemId(randomLongId());
        // mock 方法（客户已停用）
        ServiceException disabledException = new ServiceException(1, "客户已停用");
        doThrow(disabledException).when(clientService).validateClientExistsAndEnable(reqVO.getClientId());

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> oqcService.createOqc(reqVO)));
        // 断言：未保存
        assertNull(oqcMapper.selectByCode(reqVO.getCode()));
    }

    @Test
    public void testCreateOqc_itemDisabled() {
        // 准备参数
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setCode("OQC-TEST-002");
        reqVO.setClientId(randomLongId());
        reqVO.setItemId(randomLongId());
        // mock 方法（物料已停用）
        ServiceException disabledException = new ServiceException(1, "物料已停用");
        when(itemService.validateItemExistsAndEnable(reqVO.getItemId())).thenThrow(disabledException);

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> oqcService.createOqc(reqVO)));
        // 断言：未保存
        assertNull(oqcMapper.selectByCode(reqVO.getCode()));
    }

    @Test
    public void testUpdateOqc_clientDisabledNotChanged() {
        // mock 数据（没有来源单据）
        MesQcOqcDO dbOqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(null);
            o.setSourceDocId(null);
            o.setSourceLineId(null);
        });
        oqcMapper.insert(dbOqc);
        // 准备参数（客户不变，请求里的来源单据不生效）
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setId(dbOqc.getId());
        reqVO.setCode("OQC-TEST-003");
        reqVO.setClientId(dbOqc.getClientId());
        reqVO.setItemId(dbOqc.getItemId());
        reqVO.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
        reqVO.setSourceLineId(randomLongId());
        // mock 方法（客户已停用）
        ServiceException disabledException = new ServiceException(1, "客户已停用");
        doThrow(disabledException).when(clientService).validateClientExistsAndEnable(reqVO.getClientId());

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> oqcService.updateOqc(reqVO)));
        // 断言：未更新
        assertEquals(dbOqc.getCode(), oqcMapper.selectById(dbOqc.getId()).getCode());
    }

    @Test
    public void testValidateOqcSaveData_createFromSource() {
        // 准备参数
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setCode("OQC-TEST-004");
        reqVO.setClientId(randomLongId());
        reqVO.setItemId(randomLongId());
        reqVO.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
        reqVO.setSourceLineId(randomLongId());

        // 调用
        oqcService.validateOqcSaveData(reqVO, null);
        // 断言：来源单据带入的客户、物料只校验存在
        verify(clientService).validateClientExists(reqVO.getClientId());
        verify(clientService, never()).validateClientExistsAndEnable(any());
        verify(itemService).validateItemExists(reqVO.getItemId());
        verify(itemService, never()).validateItemExistsAndEnable(any());
    }

    @Test
    public void testUpdateOqc_fromSource() {
        // mock 数据（来源为销售出库单）
        MesQcOqcDO dbOqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
            o.setSourceLineId(randomLongId());
        });
        oqcMapper.insert(dbOqc);
        // 准备参数
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setId(dbOqc.getId());
        reqVO.setCode("OQC-TEST-005");
        reqVO.setClientId(dbOqc.getClientId());
        reqVO.setItemId(dbOqc.getItemId());

        // 调用
        oqcService.updateOqc(reqVO);
        // 断言：更新成功
        assertEquals(reqVO.getCode(), oqcMapper.selectById(dbOqc.getId()).getCode());
        // 断言：来源单据带入的客户、物料只校验存在
        verify(clientService).validateClientExists(reqVO.getClientId());
        verify(clientService, never()).validateClientExistsAndEnable(any());
        verify(itemService).validateItemExists(reqVO.getItemId());
        verify(itemService, never()).validateItemExistsAndEnable(any());
    }

    @Test
    public void testUpdateOqc_fromSource_changeToDisabledClient() {
        // mock 数据（来源为销售出库单）
        MesQcOqcDO dbOqc = randomPojo(MesQcOqcDO.class, o -> {
            o.setStatus(MesQcStatusEnum.DRAFT.getStatus());
            o.setSourceDocType(MesBizTypeConstants.WM_PRODUCT_SALES);
            o.setSourceLineId(randomLongId());
            o.setClientId(1L);
        });
        oqcMapper.insert(dbOqc);
        // 准备参数（改选客户）
        MesQcOqcSaveReqVO reqVO = new MesQcOqcSaveReqVO();
        reqVO.setId(dbOqc.getId());
        reqVO.setCode("OQC-TEST-006");
        reqVO.setClientId(2L);
        reqVO.setItemId(dbOqc.getItemId());
        // mock 方法（客户已停用）
        ServiceException disabledException = new ServiceException(1, "客户已停用");
        doThrow(disabledException).when(clientService).validateClientExistsAndEnable(reqVO.getClientId());

        // 调用，并断言异常
        assertSame(disabledException, assertThrows(ServiceException.class, () -> oqcService.updateOqc(reqVO)));
        // 断言：未更新
        assertEquals(dbOqc.getClientId(), oqcMapper.selectById(dbOqc.getId()).getClientId());
    }

    @Test
    public void testGetOqc_success() {
        // mock 数据
        MesQcOqcDO dbOqc = randomPojo(MesQcOqcDO.class);
        oqcMapper.insert(dbOqc);
        // 准备参数
        Long id = dbOqc.getId();

        // 调用
        MesQcOqcDO oqc = oqcService.getOqc(id);
        // 断言
        assertEquals(id, oqc.getId());
        assertEquals(dbOqc.getCode(), oqc.getCode());
    }

    @Test
    public void testGetOqc_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用
        MesQcOqcDO oqc = oqcService.getOqc(id);
        // 断言
        assertNull(oqc);
    }

}
