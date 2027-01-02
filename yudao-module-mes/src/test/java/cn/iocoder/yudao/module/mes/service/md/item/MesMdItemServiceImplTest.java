package cn.iocoder.yudao.module.mes.service.md.item;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.MesMdItemImportExcelVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.MesMdItemImportRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.MesMdItemSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.md.unitmeasure.MesMdUnitMeasureService;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_TYPE_IS_DISABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_TYPE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_TYPE_NOT_LEAF;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_UNIT_MEASURE_IS_DISABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_UNIT_MEASURE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesMdItemServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesMdItemServiceImpl.class)
public class MesMdItemServiceImplTest extends BaseDbUnitTest {

    /**
     * 物料分类编号
     */
    private static final Long ITEM_TYPE_ID = 10L;
    /**
     * 计量单位编号
     */
    private static final Long UNIT_MEASURE_ID = 20L;

    @Resource
    private MesMdItemServiceImpl itemService;

    @Resource
    private MesMdItemMapper itemMapper;

    @MockitoBean
    private MesMdItemTypeService itemTypeService;
    @MockitoBean
    private MesMdUnitMeasureService unitMeasureService;
    @MockitoBean
    private MesMdItemBatchConfigService itemBatchConfigService;
    @MockitoBean
    private MesMdProductBomService productBomService;
    @MockitoBean
    private MesMdProductSopService productSopService;
    @MockitoBean
    private MesMdProductSipService productSipService;
    @MockitoBean
    private MesWmBarcodeService barcodeService;
    @MockitoBean
    private MesMdAutoCodeRecordService autoCodeRecordService;

    @Test
    public void testCreateItem_success() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();

        // 调用
        Long id = itemService.createItem(reqVO);
        // 断言：物料已保存，默认禁用
        MesMdItemDO item = itemMapper.selectById(id);
        assertNotNull(item);
        assertEquals(ITEM_TYPE_ID, item.getItemTypeId());
        assertEquals(UNIT_MEASURE_ID, item.getUnitMeasureId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), item.getStatus());
        // 断言：校验了分类、计量单位存在且启用
        verify(itemTypeService).validateItemTypeExistsAndEnable(eq(ITEM_TYPE_ID));
        verify(unitMeasureService).validateUnitMeasureExistsAndEnable(eq(UNIT_MEASURE_ID));
    }

    @Test
    public void testCreateItem_itemTypeNotExists() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        // mock 方法（分类不存在）
        doThrow(exception(MD_ITEM_TYPE_NOT_EXISTS)).when(itemTypeService)
                .validateItemTypeExistsAndEnable(eq(ITEM_TYPE_ID));

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), MD_ITEM_TYPE_NOT_EXISTS);
        // 断言：未插入
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testCreateItem_itemTypeNotLeaf() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        // mock 方法（分类下有子分类）
        when(itemTypeService.getChildItemTypeList(eq(ITEM_TYPE_ID))).thenReturn(Collections.singletonList(
                new MesMdItemTypeDO().setId(11L).setParentId(ITEM_TYPE_ID)));

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), MD_ITEM_TYPE_NOT_LEAF);
        // 断言：未插入
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testCreateItem_unitMeasureNotExists() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        // mock 方法（计量单位不存在）
        doThrow(exception(MD_UNIT_MEASURE_NOT_EXISTS)).when(unitMeasureService)
                .validateUnitMeasureExistsAndEnable(eq(UNIT_MEASURE_ID));

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), MD_UNIT_MEASURE_NOT_EXISTS);
        // 断言：未插入
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testCreateItem_itemTypeDisable() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        // mock 方法（分类已停用）
        mockItemTypeDisable(ITEM_TYPE_ID);

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), MD_ITEM_TYPE_IS_DISABLE);
        // 断言：未插入
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testCreateItem_unitMeasureDisable() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        // mock 方法（计量单位已停用）
        mockUnitMeasureDisable(UNIT_MEASURE_ID);

        // 调用，并断言异常
        assertServiceException(() -> itemService.createItem(reqVO), MD_UNIT_MEASURE_IS_DISABLE);
        // 断言：未插入
        assertEquals(0L, itemMapper.selectCount());
    }

    @Test
    public void testUpdateItem_success() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数（只更换分类）
        Long newItemTypeId = 11L;
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        reqVO.setItemTypeId(newItemTypeId);

        // 调用
        itemService.updateItem(reqVO);
        // 断言：更新成功
        MesMdItemDO dbItem = itemMapper.selectById(item.getId());
        assertEquals("螺丝", dbItem.getName());
        assertEquals(newItemTypeId, dbItem.getItemTypeId());
        assertEquals(UNIT_MEASURE_ID, dbItem.getUnitMeasureId());
        // 断言：校验了分类、计量单位存在且启用
        verify(itemTypeService).validateItemTypeExistsAndEnable(eq(newItemTypeId));
        verify(unitMeasureService).validateUnitMeasureExistsAndEnable(eq(UNIT_MEASURE_ID));
    }

    @Test
    public void testUpdateItem_keepItemTypeDisable() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数（分类、计量单位都不变）
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        // mock 方法（原分类已停用）
        mockItemTypeDisable(ITEM_TYPE_ID);

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_ITEM_TYPE_IS_DISABLE);
        // 断言：未更新
        assertEquals(item.getName(), itemMapper.selectById(item.getId()).getName());
    }

    @Test
    public void testUpdateItem_keepUnitMeasureDisable() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数（分类、计量单位都不变）
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        // mock 方法（原计量单位已停用）
        mockUnitMeasureDisable(UNIT_MEASURE_ID);

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_UNIT_MEASURE_IS_DISABLE);
        // 断言：未更新
        assertEquals(item.getName(), itemMapper.selectById(item.getId()).getName());
    }

    @Test
    public void testUpdateItem_changeItemTypeDisable() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数
        Long newItemTypeId = 11L;
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        reqVO.setItemTypeId(newItemTypeId);
        // mock 方法（新分类已停用）
        mockItemTypeDisable(newItemTypeId);

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_ITEM_TYPE_IS_DISABLE);
        // 断言：未更新
        assertEquals(ITEM_TYPE_ID, itemMapper.selectById(item.getId()).getItemTypeId());
    }

    @Test
    public void testUpdateItem_changeUnitMeasureDisable() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数
        Long newUnitMeasureId = 21L;
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        reqVO.setUnitMeasureId(newUnitMeasureId);
        // mock 方法（新计量单位已停用）
        mockUnitMeasureDisable(newUnitMeasureId);

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_UNIT_MEASURE_IS_DISABLE);
        // 断言：未更新
        assertEquals(UNIT_MEASURE_ID, itemMapper.selectById(item.getId()).getUnitMeasureId());
    }

    @Test
    public void testUpdateItem_keepItemTypeNotLeaf() {
        // mock 数据
        MesMdItemDO item = insertItem("ITEM001");
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(item.getId());
        // mock 方法（原分类下有子分类）
        when(itemTypeService.getChildItemTypeList(eq(ITEM_TYPE_ID))).thenReturn(Collections.singletonList(
                new MesMdItemTypeDO().setId(11L).setParentId(ITEM_TYPE_ID)));

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_ITEM_TYPE_NOT_LEAF);
    }

    @Test
    public void testUpdateItem_notExists() {
        // 准备参数
        MesMdItemSaveReqVO reqVO = createItemSaveReqVO();
        reqVO.setId(randomLongId());

        // 调用，并断言异常
        assertServiceException(() -> itemService.updateItem(reqVO), MD_ITEM_NOT_EXISTS);
    }

    @Test
    public void testImportItemList_partialFailure() {
        // 准备参数
        Long notExistsTypeId = 98L;
        Long parentTypeId = 99L;
        MesMdItemImportExcelVO unitNotExists = createItemImportExcelVO("I001", "UNKNOWN", ITEM_TYPE_ID);
        MesMdItemImportExcelVO typeNotExists = createItemImportExcelVO("I002", "KG", notExistsTypeId);
        MesMdItemImportExcelVO typeNotLeaf = createItemImportExcelVO("I003", "KG", parentTypeId);
        MesMdItemImportExcelVO success = createItemImportExcelVO("I004", "KG", ITEM_TYPE_ID);
        // mock 方法（计量单位）
        mockUnitMeasureByCode("KG", UNIT_MEASURE_ID, CommonStatusEnum.ENABLE);
        // mock 方法（分类不存在、分类下有子分类）
        doThrow(exception(MD_ITEM_TYPE_NOT_EXISTS)).when(itemTypeService)
                .validateItemTypeExistsAndEnable(eq(notExistsTypeId));
        when(itemTypeService.getChildItemTypeList(eq(parentTypeId))).thenReturn(Collections.singletonList(
                new MesMdItemTypeDO().setId(100L).setParentId(parentTypeId)));

        // 调用
        MesMdItemImportRespVO respVO = itemService.importItemList(
                Arrays.asList(unitNotExists, typeNotExists, typeNotLeaf, success), false);
        // 断言：逐行返回失败原因
        assertEquals(3, respVO.getFailureCodes().size());
        assertEquals("单位编码[UNKNOWN]不存在", respVO.getFailureCodes().get("I001"));
        assertEquals(MD_ITEM_TYPE_NOT_EXISTS.getMsg(), respVO.getFailureCodes().get("I002"));
        assertEquals(MD_ITEM_TYPE_NOT_LEAF.getMsg(), respVO.getFailureCodes().get("I003"));
        // 断言：失败行不影响其它行导入
        assertEquals(Collections.singletonList("I004"), respVO.getCreateCodes());
        assertEquals(1L, itemMapper.selectCount());
        MesMdItemDO item = itemMapper.selectByCode("I004");
        assertEquals(UNIT_MEASURE_ID, item.getUnitMeasureId());
        assertEquals(ITEM_TYPE_ID, item.getItemTypeId());
    }

    @Test
    public void testImportItemList_createDisable() {
        // 准备参数
        Long disableTypeId = 11L;
        MesMdItemImportExcelVO typeDisable = createItemImportExcelVO("I001", "KG", disableTypeId);
        MesMdItemImportExcelVO unitDisable = createItemImportExcelVO("I002", "G", ITEM_TYPE_ID);
        MesMdItemImportExcelVO success = createItemImportExcelVO("I003", "KG", ITEM_TYPE_ID);
        // mock 方法
        mockItemTypeDisable(disableTypeId);
        mockUnitMeasureByCode("KG", UNIT_MEASURE_ID, CommonStatusEnum.ENABLE);
        mockUnitMeasureByCode("G", 21L, CommonStatusEnum.DISABLE);

        // 调用
        MesMdItemImportRespVO respVO = itemService.importItemList(
                Arrays.asList(typeDisable, unitDisable, success), true);
        // 断言
        assertEquals(2, respVO.getFailureCodes().size());
        assertEquals(MD_ITEM_TYPE_IS_DISABLE.getMsg(), respVO.getFailureCodes().get("I001"));
        assertEquals(MD_UNIT_MEASURE_IS_DISABLE.getMsg(), respVO.getFailureCodes().get("I002"));
        assertEquals(Collections.singletonList("I003"), respVO.getCreateCodes());
        assertEquals(1L, itemMapper.selectCount());
    }

    @Test
    public void testImportItemList_updateDisable() {
        // mock 数据
        insertItem("I001");
        insertItem("I002");
        insertItem("I003");
        // 准备参数
        Long enableTypeId = 12L;
        Long enableUnitMeasureId = 21L;
        MesMdItemImportExcelVO keepType = createItemImportExcelVO("I001", "G", ITEM_TYPE_ID);
        MesMdItemImportExcelVO keepUnit = createItemImportExcelVO("I002", "KG", enableTypeId);
        MesMdItemImportExcelVO success = createItemImportExcelVO("I003", "G", enableTypeId);
        // mock 方法（原分类、原计量单位已停用）
        mockItemTypeDisable(ITEM_TYPE_ID);
        mockUnitMeasureByCode("KG", UNIT_MEASURE_ID, CommonStatusEnum.DISABLE);
        mockUnitMeasureByCode("G", enableUnitMeasureId, CommonStatusEnum.ENABLE);

        // 调用
        MesMdItemImportRespVO respVO = itemService.importItemList(
                Arrays.asList(keepType, keepUnit, success), true);
        // 断言：未更换已停用分类、计量单位的行失败，且未更新
        assertEquals(2, respVO.getFailureCodes().size());
        assertEquals(MD_ITEM_TYPE_IS_DISABLE.getMsg(), respVO.getFailureCodes().get("I001"));
        assertEquals(MD_UNIT_MEASURE_IS_DISABLE.getMsg(), respVO.getFailureCodes().get("I002"));
        assertEquals(UNIT_MEASURE_ID, itemMapper.selectByCode("I001").getUnitMeasureId());
        assertEquals(ITEM_TYPE_ID, itemMapper.selectByCode("I002").getItemTypeId());
        // 断言：失败行不影响其它行更新
        assertEquals(Collections.singletonList("I003"), respVO.getUpdateCodes());
        MesMdItemDO item = itemMapper.selectByCode("I003");
        assertEquals(enableTypeId, item.getItemTypeId());
        assertEquals(enableUnitMeasureId, item.getUnitMeasureId());
    }

    @Test
    public void testImportItemList_updateNotSupport() {
        // mock 数据
        insertItem("I001");
        // mock 方法
        mockUnitMeasureByCode("KG", UNIT_MEASURE_ID, CommonStatusEnum.ENABLE);

        // 调用
        MesMdItemImportRespVO respVO = itemService.importItemList(Collections.singletonList(
                createItemImportExcelVO("I001", "KG", ITEM_TYPE_ID)), false);
        // 断言
        assertEquals(Collections.singletonMap("I001", "物料编码已存在"), respVO.getFailureCodes());
        assertEquals(Collections.emptyList(), respVO.getUpdateCodes());
    }

    private MesMdItemDO insertItem(String code) {
        MesMdItemDO item = MesMdItemDO.builder().code(code).name("物料" + code)
                .itemTypeId(ITEM_TYPE_ID).unitMeasureId(UNIT_MEASURE_ID)
                .status(CommonStatusEnum.DISABLE.getStatus())
                .minStock(BigDecimal.ZERO).maxStock(BigDecimal.ZERO).build();
        itemMapper.insert(item);
        return item;
    }

    private void mockItemTypeDisable(Long id) {
        doThrow(exception(MD_ITEM_TYPE_IS_DISABLE)).when(itemTypeService).validateItemTypeExistsAndEnable(eq(id));
    }

    private void mockUnitMeasureDisable(Long id) {
        doThrow(exception(MD_UNIT_MEASURE_IS_DISABLE)).when(unitMeasureService)
                .validateUnitMeasureExistsAndEnable(eq(id));
    }

    private void mockUnitMeasureByCode(String code, Long id, CommonStatusEnum status) {
        when(unitMeasureService.getUnitMeasureByCode(eq(code))).thenReturn(new MesMdUnitMeasureDO()
                .setId(id).setCode(code).setStatus(status.getStatus()));
    }

    private static MesMdItemSaveReqVO createItemSaveReqVO() {
        MesMdItemSaveReqVO reqVO = new MesMdItemSaveReqVO();
        reqVO.setCode("ITEM001");
        reqVO.setName("螺丝");
        reqVO.setItemTypeId(ITEM_TYPE_ID);
        reqVO.setUnitMeasureId(UNIT_MEASURE_ID);
        return reqVO;
    }

    private static MesMdItemImportExcelVO createItemImportExcelVO(String code, String unitMeasureCode, Long itemTypeId) {
        return MesMdItemImportExcelVO.builder().code(code).name("物料" + code)
                .unitMeasureCode(unitMeasureCode).itemTypeId(itemTypeId).build();
    }

}
