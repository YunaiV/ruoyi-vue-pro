package cn.iocoder.yudao.module.mes.service.wm.warehouse;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.warehouse.MesWmWarehouseAreaMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmWarehouseAreaServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class MesWmWarehouseAreaServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 仓库编号
     */
    private static final Long WAREHOUSE_ID = 1L;
    /**
     * 库区编号
     */
    private static final Long LOCATION_ID = 10L;
    /**
     * 库位编号
     */
    private static final Long AREA_ID = 100L;

    @InjectMocks
    private MesWmWarehouseAreaServiceImpl areaService;

    @Mock
    private MesWmWarehouseAreaMapper areaMapper;
    @Mock
    private MesWmWarehouseLocationService locationService;

    @Test
    public void testValidateWarehouseAreaExists_disable() {
        // mock 方法
        MesWmWarehouseAreaDO area = buildArea(CommonStatusEnum.DISABLE);
        when(areaMapper.selectById(AREA_ID)).thenReturn(area);

        // 调用
        MesWmWarehouseAreaDO result = areaService.validateWarehouseAreaExists(AREA_ID);
        // 断言：只校验存在，停用库位仍可用于库存事务与冲回
        assertSame(area, result);
    }

    @Test
    public void testValidateWarehouseAreaExistsAndEnable_success() {
        // mock 方法
        MesWmWarehouseAreaDO area = buildArea(CommonStatusEnum.ENABLE);
        when(areaMapper.selectById(AREA_ID)).thenReturn(area);

        // 调用
        MesWmWarehouseAreaDO result = areaService.validateWarehouseAreaExistsAndEnable(AREA_ID);
        // 断言
        assertSame(area, result);
    }

    @Test
    public void testValidateWarehouseAreaExistsAndEnable_notExists() {
        // mock 方法
        when(areaMapper.selectById(AREA_ID)).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> areaService.validateWarehouseAreaExistsAndEnable(AREA_ID),
                WM_WAREHOUSE_AREA_NOT_EXISTS);
    }

    @Test
    public void testValidateWarehouseAreaExistsAndEnable_disable() {
        // mock 方法
        when(areaMapper.selectById(AREA_ID)).thenReturn(buildArea(CommonStatusEnum.DISABLE));

        // 调用，并断言异常
        assertServiceException(() -> areaService.validateWarehouseAreaExistsAndEnable(AREA_ID),
                WM_WAREHOUSE_AREA_IS_DISABLE);
    }

    @Test
    public void testValidateWarehouseAreaExists_relationSuccess() {
        // mock 方法
        when(areaMapper.selectById(AREA_ID)).thenReturn(buildArea(CommonStatusEnum.ENABLE));
        when(locationService.validateWarehouseLocationExists(LOCATION_ID)).thenReturn(
                MesWmWarehouseLocationDO.builder().id(LOCATION_ID).warehouseId(WAREHOUSE_ID).build());

        // 调用，并断言
        assertDoesNotThrow(() -> areaService.validateWarehouseAreaExists(WAREHOUSE_ID, LOCATION_ID, AREA_ID));
    }

    @Test
    public void testValidateWarehouseAreaExists_relationAreaNull() {
        // 调用
        areaService.validateWarehouseAreaExists(WAREHOUSE_ID, LOCATION_ID, null);
        // 断言
        verifyNoInteractions(areaMapper, locationService);
    }

    @Test
    public void testValidateWarehouseAreaExists_relationAreaDisable() {
        // mock 方法
        when(areaMapper.selectById(AREA_ID)).thenReturn(buildArea(CommonStatusEnum.DISABLE));

        // 调用，并断言异常
        assertServiceException(() -> areaService.validateWarehouseAreaExists(WAREHOUSE_ID, LOCATION_ID, AREA_ID),
                WM_WAREHOUSE_AREA_IS_DISABLE);
    }

    @Test
    public void testValidateWarehouseAreaExists_relationInvalid() {
        // mock 方法
        when(areaMapper.selectById(AREA_ID)).thenReturn(buildArea(CommonStatusEnum.ENABLE));

        // 调用，并断言异常
        assertServiceException(() -> areaService.validateWarehouseAreaExists(WAREHOUSE_ID, 11L, AREA_ID),
                WM_WAREHOUSE_AREA_RELATION_INVALID);
    }

    private static MesWmWarehouseAreaDO buildArea(CommonStatusEnum status) {
        return MesWmWarehouseAreaDO.builder().id(AREA_ID).locationId(LOCATION_ID)
                .status(status.getStatus()).build();
    }

}
