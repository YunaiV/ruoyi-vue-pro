package cn.iocoder.yudao.module.iot.service.ota;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.core.enums.IotDeviceMessageMethodEnum;
import cn.iocoder.yudao.module.iot.core.mq.message.IotDeviceMessage;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.ota.IotOtaFirmwareDO;
import cn.iocoder.yudao.module.iot.dal.dataobject.ota.IotOtaTaskRecordDO;
import cn.iocoder.yudao.module.iot.dal.mysql.ota.IotOtaTaskRecordMapper;
import cn.iocoder.yudao.module.iot.enums.ota.IotOtaTaskRecordStatusEnum;
import cn.iocoder.yudao.module.iot.service.device.IotDeviceService;
import cn.iocoder.yudao.module.iot.service.device.message.IotDeviceMessageService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.OTA_TASK_RECORD_CANCEL_FAIL_STATUS_ERROR;
import static cn.iocoder.yudao.module.iot.enums.ErrorCodeConstants.OTA_TASK_RECORD_UPDATE_PROGRESS_FAIL_NO_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link IotOtaTaskRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(IotOtaTaskRecordServiceImpl.class)
public class IotOtaTaskRecordServiceImplTest extends BaseDbUnitTest {

    @Resource
    private IotOtaTaskRecordServiceImpl otaTaskRecordService;

    /**
     * 真实的 Mapper：用 Spy 包一层，只为了在个别用例里，往「查询」和「更新」之间插入一次状态变化
     */
    @MockitoSpyBean
    private IotOtaTaskRecordMapper otaTaskRecordMapper;

    @MockitoBean
    private IotOtaFirmwareService otaFirmwareService;
    @MockitoBean
    private IotOtaTaskService otaTaskService;
    @MockitoBean
    private IotDeviceMessageService deviceMessageService;
    @MockitoBean
    private IotDeviceService deviceService;

    @Test
    public void testGetOtaTaskRecordStatusStatistics() {
        // mock 数据（固件 100：设备 1 在任务 1 失败、在任务 2 成功，设备 2 待推送，设备 3 已取消）
        insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.FAILURE);
        insertRecord(100L, 2L, 1L, IotOtaTaskRecordStatusEnum.SUCCESS);
        insertRecord(100L, 2L, 2L, IotOtaTaskRecordStatusEnum.PENDING);
        insertRecord(100L, 1L, 3L, IotOtaTaskRecordStatusEnum.CANCELED);
        // mock 数据（其它固件的记录，不参与统计）
        insertRecord(200L, 3L, 4L, IotOtaTaskRecordStatusEnum.SUCCESS);

        // 调用：按固件统计
        Map<Integer, Long> firmwareResult = otaTaskRecordService.getOtaTaskRecordStatusStatistics(100L, null);
        // 断言：每个设备只算一次，同一设备有多条记录时成功优先
        assertEquals(IotOtaTaskRecordStatusEnum.values().length, firmwareResult.size());
        assertEquals(1L, firmwareResult.get(IotOtaTaskRecordStatusEnum.SUCCESS.getStatus()));
        assertEquals(1L, firmwareResult.get(IotOtaTaskRecordStatusEnum.PENDING.getStatus()));
        assertEquals(1L, firmwareResult.get(IotOtaTaskRecordStatusEnum.CANCELED.getStatus()));
        assertEquals(0L, firmwareResult.get(IotOtaTaskRecordStatusEnum.PUSHED.getStatus()));
        assertEquals(0L, firmwareResult.get(IotOtaTaskRecordStatusEnum.UPGRADING.getStatus()));
        assertEquals(0L, firmwareResult.get(IotOtaTaskRecordStatusEnum.FAILURE.getStatus()));

        // 调用：按固件 + 任务统计
        Map<Integer, Long> taskResult = otaTaskRecordService.getOtaTaskRecordStatusStatistics(100L, 1L);
        // 断言：只统计任务 1 的记录
        assertEquals(1L, taskResult.get(IotOtaTaskRecordStatusEnum.FAILURE.getStatus()));
        assertEquals(1L, taskResult.get(IotOtaTaskRecordStatusEnum.CANCELED.getStatus()));
        assertEquals(0L, taskResult.get(IotOtaTaskRecordStatusEnum.SUCCESS.getStatus()));
        assertEquals(0L, taskResult.get(IotOtaTaskRecordStatusEnum.PENDING.getStatus()));
    }

    @Test
    public void testUpdateOtaTaskRecordListCanceledByTaskId() {
        // mock 数据（任务 1：待推送、升级中、已成功各一条）
        IotOtaTaskRecordDO pendingRecord = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PENDING);
        IotOtaTaskRecordDO upgradingRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.UPGRADING);
        IotOtaTaskRecordDO successRecord = insertRecord(100L, 1L, 3L, IotOtaTaskRecordStatusEnum.SUCCESS);
        // mock 数据（任务 2 的待推送记录，不应被取消）
        IotOtaTaskRecordDO otherTaskRecord = insertRecord(100L, 2L, 4L, IotOtaTaskRecordStatusEnum.PENDING);

        // 调用
        otaTaskRecordService.updateOtaTaskRecordListCanceledByTaskId(1L);
        // 断言：任务 1 进行中的记录被取消
        assertRecord(pendingRecord.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_TASK);
        assertRecord(upgradingRecord.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_TASK);
        // 断言：已结束的记录、其它任务的记录不变
        assertRecord(successRecord.getId(), IotOtaTaskRecordStatusEnum.SUCCESS, null);
        assertRecord(otherTaskRecord.getId(), IotOtaTaskRecordStatusEnum.PENDING, null);
    }

    @Test
    public void testUpdateOtaTaskRecordListCanceledByTaskId_statusChangedAfterSelect() {
        // mock 数据（任务 1：两条已推送的记录）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PUSHED);
        IotOtaTaskRecordDO finishedRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.PUSHED);
        // mock 方法（查询之后、更新之前，设备 2 上报升级成功）
        doAnswer(invocation -> {
            Object records = invocation.callRealMethod();
            otaTaskRecordMapper.updateById(IotOtaTaskRecordDO.builder().id(finishedRecord.getId())
                    .status(IotOtaTaskRecordStatusEnum.SUCCESS.getStatus()).description("升级完成").build());
            return records;
        }).when(otaTaskRecordMapper).selectListByTaskIdAndStatuses(eq(1L), anyCollection());

        // 调用
        otaTaskRecordService.updateOtaTaskRecordListCanceledByTaskId(1L);
        // 断言：查询时还在进行中、更新时已经成功的记录，被 UPDATE 自身的状态条件挡住，不会被改成已取消
        assertRecord(finishedRecord.getId(), IotOtaTaskRecordStatusEnum.SUCCESS, "升级完成");
        // 断言：仍在进行中的记录被取消
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_TASK);
    }

    @Test
    public void testGetOtaTaskRecordListByDeviceIdsAndStatuses_emptyDeviceIds() {
        // mock 数据（其它设备进行中的记录，不应被查出）
        insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PENDING);

        // 调用
        List<IotOtaTaskRecordDO> records = otaTaskRecordService.getOtaTaskRecordListByDeviceIdsAndStatuses(
                Collections.emptySet(), IotOtaTaskRecordStatusEnum.IN_PROCESS_STATUSES);
        // 断言
        assertEquals(0, records.size());
    }

    @Test
    public void testCancelOtaTaskRecord_otherRecordInProcess() {
        // mock 数据（任务 1：已推送的记录，以及另一条升级中的记录）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PUSHED);
        IotOtaTaskRecordDO otherRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.UPGRADING);

        // 调用
        otaTaskRecordService.cancelOtaTaskRecord(record.getId());
        // 断言：只取消指定的记录
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_RECORD);
        assertRecord(otherRecord.getId(), IotOtaTaskRecordStatusEnum.UPGRADING, null);
        // 断言：任务下还有进行中的记录，任务不结束
        verify(otaTaskService, never()).updateOtaTaskEnded(any());
    }

    @Test
    public void testCancelOtaTaskRecord_lastRecordInProcess() {
        // mock 数据（任务 1：已推送的记录，以及一条已成功的记录）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PUSHED);
        insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.SUCCESS);
        // mock 数据（任务 2 进行中的记录，不影响任务 1 是否结束）
        insertRecord(100L, 2L, 3L, IotOtaTaskRecordStatusEnum.PENDING);

        // 调用
        otaTaskRecordService.cancelOtaTaskRecord(record.getId());
        // 断言
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_RECORD);
        // 断言：任务 1 没有进行中的记录，任务结束
        verify(otaTaskService).updateOtaTaskEnded(eq(1L));
    }

    @Test
    public void testCancelOtaTaskRecord_statusEnded() {
        // mock 数据（已成功的记录）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.SUCCESS);

        // 调用，并断言异常
        assertServiceException(() -> otaTaskRecordService.cancelOtaTaskRecord(record.getId()),
                OTA_TASK_RECORD_CANCEL_FAIL_STATUS_ERROR);
        // 断言：记录不变，任务不结束
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.SUCCESS, null);
        verify(otaTaskService, never()).updateOtaTaskEnded(any());
    }

    @Test
    public void testPushOtaTaskRecord_success() {
        // mock 数据（设备 1 待推送；设备 2 的待推送记录，不应被更新）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PENDING);
        IotOtaTaskRecordDO otherRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.PENDING);
        // 准备参数
        IotOtaFirmwareDO firmware = IotOtaFirmwareDO.builder().id(100L).version("1.0.1").build();
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);

        // 调用
        boolean result = otaTaskRecordService.pushOtaTaskRecord(record, firmware, device);
        // 断言：向设备发送升级消息
        assertTrue(result);
        ArgumentCaptor<IotDeviceMessage> messageCaptor = ArgumentCaptor.forClass(IotDeviceMessage.class);
        verify(deviceMessageService).sendDeviceMessage(messageCaptor.capture(), eq(device));
        IotDeviceMessage message = messageCaptor.getValue();
        assertEquals(IotDeviceMessageMethodEnum.OTA_UPGRADE.getMethod(), message.getMethod());
        // 断言：只有该记录变为已推送
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.PUSHED,
                "已推送，设备消息编号(" + message.getId() + ")");
        assertRecord(otherRecord.getId(), IotOtaTaskRecordStatusEnum.PENDING, null);
    }

    @Test
    public void testPushOtaTaskRecord_sendFail() {
        // mock 数据（设备 1 待推送；设备 2 的待推送记录，不应被更新）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PENDING);
        IotOtaTaskRecordDO otherRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.PENDING);
        // 准备参数
        IotOtaFirmwareDO firmware = IotOtaFirmwareDO.builder().id(100L).version("1.0.1").build();
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);
        // mock 方法（消息发送失败）
        doThrow(new IllegalStateException("设备未连接网关"))
                .when(deviceMessageService).sendDeviceMessage(any(IotDeviceMessage.class), eq(device));

        // 调用
        boolean result = otaTaskRecordService.pushOtaTaskRecord(record, firmware, device);
        // 断言：记录仍待推送，只写入失败描述
        assertFalse(result);
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.PENDING, "推送失败，错误信息(设备未连接网关)");
        assertRecord(otherRecord.getId(), IotOtaTaskRecordStatusEnum.PENDING, null);
    }

    @Test
    public void testPushOtaTaskRecord_canceledWhileSending() {
        // mock 数据
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PENDING);
        // 准备参数
        IotOtaFirmwareDO firmware = IotOtaFirmwareDO.builder().id(100L).version("1.0.1").build();
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);
        // mock 方法（消息发送期间，记录被取消）
        doAnswer(invocation -> {
            otaTaskRecordService.cancelOtaTaskRecord(record.getId());
            return invocation.getArgument(0);
        }).when(deviceMessageService).sendDeviceMessage(any(IotDeviceMessage.class), eq(device));

        // 调用
        boolean result = otaTaskRecordService.pushOtaTaskRecord(record, firmware, device);
        // 断言：推送失败，保留已取消的状态和描述
        assertFalse(result);
        assertRecord(record.getId(), IotOtaTaskRecordStatusEnum.CANCELED,
                IotOtaTaskRecordDO.DESCRIPTION_CANCEL_BY_RECORD);
    }

    @Test
    public void testUpdateOtaTaskRecordProgress_success() {
        // mock 数据（设备 1：任务 1 已推送；更早的任务 3 已失败）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PUSHED);
        IotOtaTaskRecordDO endedRecord = insertRecord(100L, 3L, 1L, IotOtaTaskRecordStatusEnum.FAILURE);
        // mock 数据（设备 2 在任务 2 的记录，不应被更新）
        IotOtaTaskRecordDO otherDeviceRecord = insertRecord(100L, 2L, 2L, IotOtaTaskRecordStatusEnum.PUSHED);
        // 准备参数
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);
        IotDeviceMessage message = buildProgressMessage("1.0.1", IotOtaTaskRecordStatusEnum.SUCCESS, 100, "升级完成");
        // mock 方法（上报的版本对应固件 100）
        when(otaFirmwareService.getOtaFirmwareByProductIdAndVersion(eq(10L), eq("1.0.1")))
                .thenReturn(IotOtaFirmwareDO.builder().id(100L).build());

        // 调用
        otaTaskRecordService.updateOtaTaskRecordProgress(device, message);
        // 断言：只更新该设备进行中的记录
        IotOtaTaskRecordDO dbRecord = otaTaskRecordMapper.selectById(record.getId());
        assertEquals(IotOtaTaskRecordStatusEnum.SUCCESS.getStatus(), dbRecord.getStatus());
        assertEquals(100, dbRecord.getProgress());
        assertEquals("升级完成", dbRecord.getDescription());
        assertRecord(endedRecord.getId(), IotOtaTaskRecordStatusEnum.FAILURE, null);
        assertRecord(otherDeviceRecord.getId(), IotOtaTaskRecordStatusEnum.PUSHED, null);
        // 断言：升级成功后更新设备固件，任务 1 没有进行中的记录，任务结束
        verify(deviceService).updateDeviceFirmware(eq(1L), eq(100L));
        verify(otaTaskService).updateOtaTaskEnded(eq(1L));
    }

    @Test
    public void testUpdateOtaTaskRecordProgress_upgrading() {
        // mock 数据（设备 1：任务 1 已推送）
        IotOtaTaskRecordDO record = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.PUSHED);
        // 准备参数
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);
        IotDeviceMessage message = buildProgressMessage("1.0.1", IotOtaTaskRecordStatusEnum.UPGRADING, 50, "下载中");
        // mock 方法（上报的版本对应固件 100）
        when(otaFirmwareService.getOtaFirmwareByProductIdAndVersion(eq(10L), eq("1.0.1")))
                .thenReturn(IotOtaFirmwareDO.builder().id(100L).build());

        // 调用
        otaTaskRecordService.updateOtaTaskRecordProgress(device, message);
        // 断言：记录进入升级中
        IotOtaTaskRecordDO dbRecord = otaTaskRecordMapper.selectById(record.getId());
        assertEquals(IotOtaTaskRecordStatusEnum.UPGRADING.getStatus(), dbRecord.getStatus());
        assertEquals(50, dbRecord.getProgress());
        assertEquals("下载中", dbRecord.getDescription());
        // 断言：升级没有结束，不更新设备固件，任务不结束
        verify(deviceService, never()).updateDeviceFirmware(any(), any());
        verify(otaTaskService, never()).updateOtaTaskEnded(any());
    }

    @Test
    public void testUpdateOtaTaskRecordProgress_noInProcessRecord() {
        // mock 数据（设备 1 只有已结束的记录；设备 2 有进行中的记录）
        IotOtaTaskRecordDO endedRecord = insertRecord(100L, 1L, 1L, IotOtaTaskRecordStatusEnum.CANCELED);
        IotOtaTaskRecordDO otherDeviceRecord = insertRecord(100L, 1L, 2L, IotOtaTaskRecordStatusEnum.PUSHED);
        // 准备参数
        IotDeviceDO device = new IotDeviceDO().setId(1L).setProductId(10L);
        IotDeviceMessage message = buildProgressMessage("1.0.1", IotOtaTaskRecordStatusEnum.SUCCESS, 100, "升级完成");

        // 调用，并断言异常
        assertServiceException(() -> otaTaskRecordService.updateOtaTaskRecordProgress(device, message),
                OTA_TASK_RECORD_UPDATE_PROGRESS_FAIL_NO_EXISTS);
        // 断言：记录不变，不更新设备固件
        assertRecord(endedRecord.getId(), IotOtaTaskRecordStatusEnum.CANCELED, null);
        assertRecord(otherDeviceRecord.getId(), IotOtaTaskRecordStatusEnum.PUSHED, null);
        verify(deviceService, never()).updateDeviceFirmware(any(), any());
    }

    private IotOtaTaskRecordDO insertRecord(Long firmwareId, Long taskId, Long deviceId,
                                            IotOtaTaskRecordStatusEnum status) {
        IotOtaTaskRecordDO record = IotOtaTaskRecordDO.builder().firmwareId(firmwareId).taskId(taskId)
                .deviceId(deviceId).status(status.getStatus()).progress(0).build();
        otaTaskRecordMapper.insert(record);
        return record;
    }

    private void assertRecord(Long id, IotOtaTaskRecordStatusEnum status, String description) {
        IotOtaTaskRecordDO record = otaTaskRecordMapper.selectById(id);
        assertEquals(status.getStatus(), record.getStatus());
        assertEquals(description, record.getDescription());
    }

    private static IotDeviceMessage buildProgressMessage(String version, IotOtaTaskRecordStatusEnum status,
                                                         Integer progress, String description) {
        Map<String, Object> params = new HashMap<>();
        params.put("version", version);
        params.put("status", status.getStatus());
        params.put("progress", progress);
        params.put("description", description);
        return IotDeviceMessage.requestOf(IotDeviceMessageMethodEnum.OTA_PROGRESS.getMethod(), params);
    }

}
