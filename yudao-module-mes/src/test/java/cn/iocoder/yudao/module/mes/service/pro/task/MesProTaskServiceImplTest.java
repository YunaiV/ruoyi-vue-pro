package cn.iocoder.yudao.module.mes.service.pro.task;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.task.vo.MesProTaskSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.task.MesProTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProTaskStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.unitmeasure.MesMdUnitMeasureService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import cn.iocoder.yudao.module.mes.service.pro.process.MesProProcessService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_TASK_ALREADY_FINISHED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * {@link MesProTaskServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesProTaskServiceImpl.class)
public class MesProTaskServiceImplTest extends BaseDbUnitTest {

    /**
     * 被操作的工单
     */
    private static final Long WORK_ORDER_ID = 1L;
    /**
     * 另一个工单，用来对照「只影响指定工单」
     */
    private static final Long OTHER_WORK_ORDER_ID = 2L;

    /**
     * 已结束任务原有的完成 / 取消时间
     */
    private static final LocalDateTime OLD_DATE = LocalDateTime.of(2026, 1, 1, 8, 0);

    @Resource
    private MesProTaskServiceImpl taskService;

    @Resource
    private MesProTaskMapper taskMapper;

    @MockitoBean
    private MesProWorkOrderService workOrderService;
    @MockitoBean
    private MesMdWorkstationService workstationService;
    @MockitoBean
    private MesProProcessService processService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdUnitMeasureService unitMeasureService;
    @MockitoBean
    private MesProRouteService routeService;
    @MockitoBean
    private MesMdAutoCodeRecordService autoCodeRecordService;

    @Test
    public void testCreateTask_workstationDisable() {
        // 准备参数
        Long workstationId = 10L;
        MesProTaskSaveReqVO reqVO = new MesProTaskSaveReqVO().setWorkOrderId(WORK_ORDER_ID)
                .setWorkstationId(workstationId).setQuantity(new BigDecimal("10"));
        // mock 方法（工作站已停用）
        ServiceException disableException = new ServiceException(1, "工作站已停用");
        when(workstationService.validateWorkstationExistsAndEnable(workstationId)).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException, assertThrows(ServiceException.class, () -> taskService.createTask(reqVO)));
        // 断言：没有新增
        assertEquals(0, taskMapper.selectCount());
    }

    @Test
    public void testUpdateTask_workstationDisable() {
        // mock 数据（任务原来就使用该工作站）
        Long workstationId = 10L;
        MesProTaskDO task = new MesProTaskDO().setWorkOrderId(WORK_ORDER_ID).setWorkstationId(workstationId)
                .setQuantity(new BigDecimal("10")).setStatus(MesProTaskStatusEnum.PREPARE.getStatus());
        taskMapper.insert(task);
        // 准备参数：工作站不变，只改数量
        MesProTaskSaveReqVO reqVO = new MesProTaskSaveReqVO().setId(task.getId())
                .setWorkstationId(workstationId).setQuantity(new BigDecimal("20"));
        // mock 方法（工作站已停用）
        ServiceException disableException = new ServiceException(1, "工作站已停用");
        when(workstationService.validateWorkstationExistsAndEnable(workstationId)).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException, assertThrows(ServiceException.class, () -> taskService.updateTask(reqVO)));
        // 断言：数量没有被修改
        assertEquals(0, new BigDecimal("10").compareTo(taskMapper.selectById(task.getId()).getQuantity()));
    }

    @Test
    public void testFinishTaskByWorkOrderId_onlyNotEndedTasks() {
        // mock 数据（工单下有草稿、已完成、已取消各一个任务；另一个工单下有一个草稿任务）
        MesProTaskDO prepareTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.PREPARE);
        MesProTaskDO finishedTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.CANCELED);
        MesProTaskDO otherTask = insertTask(OTHER_WORK_ORDER_ID, MesProTaskStatusEnum.PREPARE);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        taskService.finishTaskByWorkOrderId(WORK_ORDER_ID);
        // 断言：未结束的任务改成已完成，完成时间是本次调用的时间
        MesProTaskDO dbPrepareTask = taskMapper.selectById(prepareTask.getId());
        assertEquals(MesProTaskStatusEnum.FINISHED.getStatus(), dbPrepareTask.getStatus());
        assertDateInCall(startTime, dbPrepareTask.getFinishDate());
        assertNull(dbPrepareTask.getCancelDate());
        // 断言：已完成、已取消的任务保持原状态和原时间
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
        // 断言：另一个工单的任务不受影响
        assertTaskUnchanged(otherTask);
    }

    @Test
    public void testFinishTaskByWorkOrderId_allEnded() {
        // mock 数据（工单下的任务都已结束）
        MesProTaskDO finishedTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.CANCELED);

        // 调用
        taskService.finishTaskByWorkOrderId(WORK_ORDER_ID);
        // 断言：两种终态的任务都保持原状态和原时间
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
    }

    @Test
    public void testCancelTaskByWorkOrderId_onlyNotEndedTasks() {
        // mock 数据（工单下有草稿、已完成、已取消各一个任务；另一个工单下有一个草稿任务）
        MesProTaskDO prepareTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.PREPARE);
        MesProTaskDO finishedTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.CANCELED);
        MesProTaskDO otherTask = insertTask(OTHER_WORK_ORDER_ID, MesProTaskStatusEnum.PREPARE);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        taskService.cancelTaskByWorkOrderId(WORK_ORDER_ID);
        // 断言：未结束的任务改成已取消，取消时间是本次调用的时间
        MesProTaskDO dbPrepareTask = taskMapper.selectById(prepareTask.getId());
        assertEquals(MesProTaskStatusEnum.CANCELED.getStatus(), dbPrepareTask.getStatus());
        assertDateInCall(startTime, dbPrepareTask.getCancelDate());
        assertNull(dbPrepareTask.getFinishDate());
        // 断言：已完成、已取消的任务保持原状态和原时间
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
        // 断言：另一个工单的任务不受影响
        assertTaskUnchanged(otherTask);
    }

    @Test
    public void testCancelTaskByWorkOrderId_allEnded() {
        // mock 数据（工单下的任务都已结束）
        MesProTaskDO finishedTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.CANCELED);

        // 调用
        taskService.cancelTaskByWorkOrderId(WORK_ORDER_ID);
        // 断言：两种终态的任务都保持原状态和原时间
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
    }

    @Test
    public void testValidateTaskNotFinished_success() {
        // mock 数据（草稿任务）
        MesProTaskDO prepareTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.PREPARE);

        // 调用
        MesProTaskDO task = taskService.validateTaskNotFinished(prepareTask.getId());
        // 断言
        assertEquals(prepareTask.getId(), task.getId());
        assertEquals(MesProTaskStatusEnum.PREPARE.getStatus(), task.getStatus());
    }

    @Test
    public void testValidateTaskNotFinished_finished() {
        // mock 数据（已完成的任务）
        MesProTaskDO finishedTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.FINISHED);

        // 调用，并断言异常
        assertServiceException(() -> taskService.validateTaskNotFinished(finishedTask.getId()),
                PRO_TASK_ALREADY_FINISHED);
    }

    @Test
    public void testValidateTaskNotFinished_canceled() {
        // mock 数据（已取消的任务）
        MesProTaskDO canceledTask = insertTask(WORK_ORDER_ID, MesProTaskStatusEnum.CANCELED);

        // 调用，并断言异常
        assertServiceException(() -> taskService.validateTaskNotFinished(canceledTask.getId()),
                PRO_TASK_ALREADY_FINISHED);
    }

    /**
     * 插入一个任务；已完成的带原完成时间，已取消的带原取消时间
     */
    private MesProTaskDO insertTask(Long workOrderId, MesProTaskStatusEnum status) {
        MesProTaskDO task = new MesProTaskDO().setWorkOrderId(workOrderId).setStatus(status.getStatus());
        if (status == MesProTaskStatusEnum.FINISHED) {
            task.setFinishDate(OLD_DATE);
        } else if (status == MesProTaskStatusEnum.CANCELED) {
            task.setCancelDate(OLD_DATE);
        }
        taskMapper.insert(task);
        return task;
    }

    /**
     * 断言任务在数据库里的状态、完成时间、取消时间都和插入时一样
     */
    private void assertTaskUnchanged(MesProTaskDO task) {
        MesProTaskDO dbTask = taskMapper.selectById(task.getId());
        assertEquals(task.getStatus(), dbTask.getStatus());
        assertEquals(task.getFinishDate(), dbTask.getFinishDate());
        assertEquals(task.getCancelDate(), dbTask.getCancelDate());
    }

    /**
     * 断言时间落在「调用开始」到「现在」之间；数据库只存到微秒，两端各放宽到秒
     */
    private static void assertDateInCall(LocalDateTime startTime, LocalDateTime actual) {
        assertNotNull(actual);
        assertFalse(actual.isBefore(startTime.truncatedTo(ChronoUnit.SECONDS)));
        assertFalse(actual.isAfter(LocalDateTime.now().plusSeconds(1)));
    }

}
