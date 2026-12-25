package cn.iocoder.yudao.module.iot.service.ota;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.dal.dataobject.ota.IotOtaTaskDO;
import cn.iocoder.yudao.module.iot.dal.mysql.ota.IotOtaTaskMapper;
import cn.iocoder.yudao.module.iot.enums.ota.IotOtaTaskStatusEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.OTA_TASK_CANCEL_FAIL_STATUS_END;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link IotOtaTaskServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(IotOtaTaskServiceImpl.class)
public class IotOtaTaskServiceImplTest extends BaseDbUnitTest {

    @Resource
    private IotOtaTaskServiceImpl otaTaskService;

    /**
     * 真实的 Mapper：用 Spy 包一层，只为了在个别用例里，往「查询」和「更新」之间插入一次状态变化
     */
    @MockitoSpyBean
    private IotOtaTaskMapper otaTaskMapper;

    @MockitoBean
    private IotDeviceService deviceService;
    @MockitoBean
    private IotOtaFirmwareService otaFirmwareService;
    @MockitoBean
    private IotOtaTaskRecordService otaTaskRecordService;

    @Test
    public void testCancelOtaTask_success() {
        // mock 数据
        IotOtaTaskDO task = insertTask(IotOtaTaskStatusEnum.IN_PROGRESS);
        IotOtaTaskDO otherTask = insertTask(IotOtaTaskStatusEnum.IN_PROGRESS);

        // 调用
        otaTaskService.cancelOtaTask(task.getId());
        // 断言：只取消指定的任务，并取消它的升级记录
        assertEquals(IotOtaTaskStatusEnum.CANCELED.getStatus(), otaTaskMapper.selectById(task.getId()).getStatus());
        assertEquals(IotOtaTaskStatusEnum.IN_PROGRESS.getStatus(),
                otaTaskMapper.selectById(otherTask.getId()).getStatus());
        verify(otaTaskRecordService).updateOtaTaskRecordListCanceledByTaskId(eq(task.getId()));
    }

    @Test
    public void testCancelOtaTask_statusChangedAfterSelect() {
        // mock 数据
        IotOtaTaskDO task = insertTask(IotOtaTaskStatusEnum.IN_PROGRESS);
        // mock 方法（查询之后、更新之前，任务已结束）
        doAnswer(invocation -> {
            otaTaskMapper.updateById(new IotOtaTaskDO().setId(task.getId())
                    .setStatus(IotOtaTaskStatusEnum.END.getStatus()));
            return task;
        }).when(otaTaskMapper).selectById(eq(task.getId()));

        // 调用，并断言异常
        assertServiceException(() -> otaTaskService.cancelOtaTask(task.getId()), OTA_TASK_CANCEL_FAIL_STATUS_END);
        // 断言：任务没有被改成已取消，也不继续取消升级记录
        assertEquals(0L, otaTaskMapper.selectCountByFirmwareIdAndStatus(task.getFirmwareId(),
                IotOtaTaskStatusEnum.CANCELED.getStatus()));
        verify(otaTaskRecordService, never()).updateOtaTaskRecordListCanceledByTaskId(any());
    }

    private IotOtaTaskDO insertTask(IotOtaTaskStatusEnum status) {
        IotOtaTaskDO task = new IotOtaTaskDO().setName("升级任务").setFirmwareId(100L).setStatus(status.getStatus());
        otaTaskMapper.insert(task);
        return task;
    }

}
