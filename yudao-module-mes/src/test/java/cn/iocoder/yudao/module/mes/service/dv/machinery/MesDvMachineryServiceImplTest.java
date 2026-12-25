package cn.iocoder.yudao.module.mes.service.dv.machinery;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.MesDvMachineryImportExcelVO;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.MesDvMachineryImportRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.MesDvMachinerySaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.type.MesDvMachineryTypeListReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryTypeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.workstation.MesMdWorkshopDO;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryMapper;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkshopService;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesDvMachineryServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesDvMachineryServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesDvMachineryServiceImpl machineryService;

    @Mock
    private MesDvMachineryMapper machineryMapper;
    @Mock
    private MesDvMachineryTypeService machineryTypeService;
    @Mock
    private MesMdWorkshopService workshopService;
    @Mock
    private MesWmBarcodeService barcodeService;

    @Test
    public void testCreateMachinery_success() {
        // 准备参数
        MesDvMachinerySaveReqVO createReqVO = new MesDvMachinerySaveReqVO().setCode("M001").setName("数控机床")
                .setMachineryTypeId(1L).setWorkshopId(10L);
        // mock 方法
        when(machineryTypeService.getMachineryType(eq(1L))).thenReturn(MesDvMachineryTypeDO.builder().id(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build());
        when(workshopService.getWorkshop(eq(10L))).thenReturn(MesMdWorkshopDO.builder().id(10L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build());

        // 调用
        machineryService.createMachinery(createReqVO);
        // 断言
        ArgumentCaptor<MesDvMachineryDO> machineryCaptor = ArgumentCaptor.forClass(MesDvMachineryDO.class);
        verify(machineryMapper).insert(machineryCaptor.capture());
        assertEquals(1L, machineryCaptor.getValue().getMachineryTypeId());
        assertEquals(10L, machineryCaptor.getValue().getWorkshopId());
    }

    @Test
    public void testCreateMachinery_machineryTypeDisable() {
        // 准备参数
        MesDvMachinerySaveReqVO createReqVO = new MesDvMachinerySaveReqVO().setCode("M001").setName("数控机床")
                .setMachineryTypeId(1L).setWorkshopId(10L);
        // mock 方法
        when(machineryTypeService.getMachineryType(eq(1L))).thenReturn(MesDvMachineryTypeDO.builder().id(1L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> machineryService.createMachinery(createReqVO), DV_MACHINERY_TYPE_IS_DISABLE);
        verify(machineryMapper, never()).insert(any(MesDvMachineryDO.class));
    }

    @Test
    public void testCreateMachinery_workshopDisable() {
        // 准备参数
        MesDvMachinerySaveReqVO createReqVO = new MesDvMachinerySaveReqVO().setCode("M001").setName("数控机床")
                .setMachineryTypeId(1L).setWorkshopId(10L);
        // mock 方法
        when(machineryTypeService.getMachineryType(eq(1L))).thenReturn(MesDvMachineryTypeDO.builder().id(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build());
        when(workshopService.getWorkshop(eq(10L))).thenReturn(MesMdWorkshopDO.builder().id(10L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> machineryService.createMachinery(createReqVO), MD_WORKSHOP_IS_DISABLE);
        verify(machineryMapper, never()).insert(any(MesDvMachineryDO.class));
    }

    @Test
    public void testUpdateMachinery_machineryTypeDisable() {
        // 准备参数
        MesDvMachinerySaveReqVO updateReqVO = new MesDvMachinerySaveReqVO().setId(100L).setCode("M001")
                .setName("数控机床").setMachineryTypeId(1L).setWorkshopId(10L);
        // mock 方法（设备类型未变化，但已停用）
        when(machineryMapper.selectById(eq(100L))).thenReturn(new MesDvMachineryDO().setId(100L)
                .setMachineryTypeId(1L).setWorkshopId(10L));
        when(machineryTypeService.getMachineryType(eq(1L))).thenReturn(MesDvMachineryTypeDO.builder().id(1L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> machineryService.updateMachinery(updateReqVO), DV_MACHINERY_TYPE_IS_DISABLE);
        verify(machineryMapper, never()).updateById(any(MesDvMachineryDO.class));
    }

    @Test
    public void testUpdateMachinery_workshopDisable() {
        // 准备参数
        MesDvMachinerySaveReqVO updateReqVO = new MesDvMachinerySaveReqVO().setId(100L).setCode("M001")
                .setName("数控机床").setMachineryTypeId(1L).setWorkshopId(10L);
        // mock 方法（车间未变化，但已停用）
        when(machineryMapper.selectById(eq(100L))).thenReturn(new MesDvMachineryDO().setId(100L)
                .setMachineryTypeId(1L).setWorkshopId(10L));
        when(machineryTypeService.getMachineryType(eq(1L))).thenReturn(MesDvMachineryTypeDO.builder().id(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build());
        when(workshopService.getWorkshop(eq(10L))).thenReturn(MesMdWorkshopDO.builder().id(10L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> machineryService.updateMachinery(updateReqVO), MD_WORKSHOP_IS_DISABLE);
        verify(machineryMapper, never()).updateById(any(MesDvMachineryDO.class));
    }

    @Test
    public void testValidateMachineryTypeExistsAndEnable_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> machineryService.validateMachineryTypeExistsAndEnable(1L),
                DV_MACHINERY_TYPE_NOT_EXISTS);
    }

    @Test
    public void testValidateWorkshopExistsAndEnable_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> machineryService.validateWorkshopExistsAndEnable(10L), MD_WORKSHOP_NOT_EXISTS);
    }

    @Test
    public void testImportMachineryList_duplicateCodeUsesFirst() {
        // 准备参数
        List<MesDvMachineryImportExcelVO> importList = Collections.singletonList(MesDvMachineryImportExcelVO.builder()
                .code("M001").name("数控机床").machineryTypeCode("T001").workshopCode("W001").build());
        // mock 方法（设备类型、车间的编码各有两条重复，按先出现的一条）
        when(machineryTypeService.getMachineryTypeList(any(MesDvMachineryTypeListReqVO.class))).thenReturn(Arrays.asList(
                MesDvMachineryTypeDO.builder().id(1L).code("T001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                MesDvMachineryTypeDO.builder().id(2L).code("T001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()));
        when(workshopService.getWorkshopListByStatus(eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(Arrays.asList(
                MesMdWorkshopDO.builder().id(10L).code("W001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                MesMdWorkshopDO.builder().id(20L).code("W001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()));

        // 调用
        MesDvMachineryImportRespVO respVO = machineryService.importMachineryList(importList, false);
        // 断言
        assertEquals(Collections.singletonList("M001"), respVO.getCreateCodes());
        assertTrue(respVO.getFailureCodes().isEmpty());
        ArgumentCaptor<MesDvMachineryDO> machineryCaptor = ArgumentCaptor.forClass(MesDvMachineryDO.class);
        verify(machineryMapper).insert(machineryCaptor.capture());
        assertEquals(1L, machineryCaptor.getValue().getMachineryTypeId());
        assertEquals(10L, machineryCaptor.getValue().getWorkshopId());
    }

    @Test
    public void testImportMachineryList_codeNotExists() {
        // 准备参数
        List<MesDvMachineryImportExcelVO> importList = Arrays.asList(
                MesDvMachineryImportExcelVO.builder().code("M001").name("数控机床")
                        .machineryTypeCode("T404").workshopCode("W001").build(),
                MesDvMachineryImportExcelVO.builder().code("M002").name("数控机床")
                        .machineryTypeCode("T001").workshopCode("W404").build());
        // mock 方法（没有设备类型、车间时得到空 Map）
        when(machineryTypeService.getMachineryTypeList(any(MesDvMachineryTypeListReqVO.class)))
                .thenReturn(Collections.singletonList(MesDvMachineryTypeDO.builder().id(1L).code("T001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()));
        when(workshopService.getWorkshopListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(Collections.emptyList());

        // 调用
        MesDvMachineryImportRespVO respVO = machineryService.importMachineryList(importList, false);
        // 断言
        assertTrue(respVO.getCreateCodes().isEmpty());
        assertEquals("设备类型编码[T404]不存在", respVO.getFailureCodes().get("M001"));
        assertEquals("车间编码[W404]不存在", respVO.getFailureCodes().get("M002"));
    }

    @Test
    public void testImportMachineryList_machineryTypeDisable() {
        // 准备参数
        List<MesDvMachineryImportExcelVO> importList = Collections.singletonList(MesDvMachineryImportExcelVO.builder()
                .code("M001").name("数控机床").machineryTypeCode("T001").workshopCode("W001").build());
        // mock 方法
        when(machineryTypeService.getMachineryTypeList(any(MesDvMachineryTypeListReqVO.class)))
                .thenReturn(Collections.singletonList(MesDvMachineryTypeDO.builder().id(1L).code("T001")
                        .status(CommonStatusEnum.DISABLE.getStatus()).build()));
        when(workshopService.getWorkshopListByStatus(eq(CommonStatusEnum.ENABLE.getStatus())))
                .thenReturn(Collections.singletonList(MesMdWorkshopDO.builder().id(10L).code("W001")
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()));

        // 调用
        MesDvMachineryImportRespVO respVO = machineryService.importMachineryList(importList, true);
        // 断言
        assertTrue(respVO.getCreateCodes().isEmpty());
        assertTrue(respVO.getUpdateCodes().isEmpty());
        assertEquals("设备类型编码[T001]已停用", respVO.getFailureCodes().get("M001"));
        verify(machineryMapper, never()).insert(any(MesDvMachineryDO.class));
        verify(machineryMapper, never()).updateById(any(MesDvMachineryDO.class));
    }

}
