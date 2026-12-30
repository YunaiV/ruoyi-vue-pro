package cn.iocoder.yudao.module.iot.service.device;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceGroupDO;
import cn.iocoder.yudao.module.iot.dal.mysql.device.IotDeviceGroupMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DEVICE_GROUP_IS_DISABLE;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.DEVICE_GROUP_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link IotDeviceGroupServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class IotDeviceGroupServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private IotDeviceGroupServiceImpl deviceGroupService;

    @Mock
    private IotDeviceGroupMapper deviceGroupMapper;

    @Test
    public void testValidateDeviceGroupList_empty() {
        // 调用
        List<IotDeviceGroupDO> result = deviceGroupService.validateDeviceGroupList(Collections.emptyList());
        // 断言：返回空列表，不查询数据库
        assertTrue(result.isEmpty());
        verifyNoInteractions(deviceGroupMapper);
    }

    @Test
    public void testValidateDeviceGroupList_disabled() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法：一个启用，一个停用
        when(deviceGroupMapper.selectByIds(ids)).thenReturn(Arrays.asList(
                buildDeviceGroup(1L, "启用分组", CommonStatusEnum.ENABLE),
                buildDeviceGroup(2L, "停用分组", CommonStatusEnum.DISABLE)));

        // 调用，并断言异常
        assertServiceException(() -> deviceGroupService.validateDeviceGroupList(ids),
                DEVICE_GROUP_IS_DISABLE, "停用分组");
    }

    @Test
    public void testValidateDeviceGroupList_notExists() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法：只查到其中一个分组
        when(deviceGroupMapper.selectByIds(ids)).thenReturn(Collections.singletonList(
                buildDeviceGroup(1L, "启用分组", CommonStatusEnum.ENABLE)));

        // 调用，并断言异常
        assertServiceException(() -> deviceGroupService.validateDeviceGroupList(ids), DEVICE_GROUP_NOT_EXISTS);
    }

    @Test
    public void testValidateDeviceGroupList_enabled() {
        // 准备参数
        List<Long> ids = Arrays.asList(1L, 2L);
        // mock 方法
        List<IotDeviceGroupDO> groups = Arrays.asList(
                buildDeviceGroup(1L, "分组一", CommonStatusEnum.ENABLE),
                buildDeviceGroup(2L, "分组二", CommonStatusEnum.ENABLE));
        when(deviceGroupMapper.selectByIds(ids)).thenReturn(groups);

        // 调用
        List<IotDeviceGroupDO> result = deviceGroupService.validateDeviceGroupList(ids);
        // 断言
        assertEquals(groups, result);
    }

    private static IotDeviceGroupDO buildDeviceGroup(Long id, String name, CommonStatusEnum status) {
        return IotDeviceGroupDO.builder().id(id).name(name).status(status.getStatus()).build();
    }

}
