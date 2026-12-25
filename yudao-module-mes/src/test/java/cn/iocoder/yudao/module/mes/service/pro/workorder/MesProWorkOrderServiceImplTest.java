package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.task.MesProTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProTaskStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderSourceTypeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemBatchConfigService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.md.unitmeasure.MesMdUnitMeasureService;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import cn.iocoder.yudao.module.mes.service.pro.process.MesProProcessService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteService;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskServiceImpl;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_CONFIRMED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_PREPARE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * {@link MesProWorkOrderServiceImpl} 的单元测试类
 *
 * 工单完成 / 取消会级联任务，所以任务 Service 也用真实实现，一起落库后回查
 *
 * @author 芋道源码
 */
@Import({MesProWorkOrderServiceImpl.class, MesProTaskServiceImpl.class, ValidationAutoConfiguration.class})
public class MesProWorkOrderServiceImplTest extends BaseDbUnitTest {

    /**
     * 已结束的工单、任务原有的完成 / 取消时间
     */
    private static final LocalDateTime OLD_DATE = LocalDateTime.of(2026, 1, 1, 8, 0);

    @Resource
    private MesProWorkOrderServiceImpl workOrderService;

    @Resource
    private MesProWorkOrderMapper workOrderMapper;
    @Resource
    private MesProTaskMapper taskMapper;

    @MockitoBean
    private MesProWorkOrderBomService workOrderBomService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesMdItemBatchConfigService itemBatchConfigService;
    @MockitoBean
    private MesWmBarcodeService barcodeService;
    @MockitoBean
    private MesMdWorkstationService workstationService;
    @MockitoBean
    private MesProProcessService processService;
    @MockitoBean
    private MesMdUnitMeasureService unitMeasureService;
    @MockitoBean
    private MesProRouteService routeService;
    @MockitoBean
    private MesMdAutoCodeRecordService autoCodeRecordService;

    @Test
    public void testCreateWorkOrder_decimalQuantity() {
        // 调用：主工单取最小数量 0.01
        Long parentId = workOrderService.createWorkOrder(buildWorkOrderSaveReqVO("WO-001", "0.01"));
        // 断言：按 0.01 落库，没有父工单
        MesProWorkOrderDO dbParent = workOrderMapper.selectById(parentId);
        assertEquals(0, new BigDecimal("0.01").compareTo(dbParent.getQuantity()));
        assertEquals(MesProWorkOrderDO.PARENT_ID_NULL, dbParent.getParentId());

        // 调用：子工单取小于 1 的数量 0.5
        Long childId = workOrderService.createWorkOrder(
                buildWorkOrderSaveReqVO("WO-001-1", "0.5").setParentId(parentId));
        // 断言：按 0.5 落库，挂在父工单下
        MesProWorkOrderDO dbChild = workOrderMapper.selectById(childId);
        assertEquals(0, new BigDecimal("0.5").compareTo(dbChild.getQuantity()));
        assertEquals(parentId, dbChild.getParentId());
    }

    @Test
    public void testCreateWorkOrder_quantityTooSmall() {
        // 准备参数
        MesProWorkOrderSaveReqVO reqVO = buildWorkOrderSaveReqVO("WO-001", "0.00");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> workOrderService.createWorkOrder(reqVO));
        // 断言：没有新增
        assertEquals(0, workOrderMapper.selectCount());
    }

    @Test
    public void testCreateWorkOrder_quantityScaleExceeded() {
        // 准备参数：3 位小数
        MesProWorkOrderSaveReqVO reqVO = buildWorkOrderSaveReqVO("WO-001", "0.015");

        // 调用，并断言异常
        assertThrows(ConstraintViolationException.class, () -> workOrderService.createWorkOrder(reqVO));
        // 断言：没有新增
        assertEquals(0, workOrderMapper.selectCount());
    }

    @Test
    public void testCreateWorkOrder_productDisable() {
        // 准备参数
        MesProWorkOrderSaveReqVO reqVO = buildWorkOrderSaveReqVO("WO-001", "1");
        // mock 方法（产品已停用）
        ServiceException disableException = new ServiceException(1, "产品已停用");
        when(itemService.validateItemExistsAndEnable(reqVO.getProductId())).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException,
                assertThrows(ServiceException.class, () -> workOrderService.createWorkOrder(reqVO)));
        // 断言：没有新增
        assertEquals(0, workOrderMapper.selectCount());
    }

    @Test
    public void testUpdateWorkOrder_productDisable() {
        // mock 数据（草稿工单，创建时产品可用）
        Long id = workOrderService.createWorkOrder(buildWorkOrderSaveReqVO("WO-001", "1"));
        // 准备参数：产品不变，只改数量
        MesProWorkOrderSaveReqVO reqVO = buildWorkOrderSaveReqVO("WO-001", "2").setId(id);
        // mock 方法（产品已停用）
        ServiceException disableException = new ServiceException(1, "产品已停用");
        when(itemService.validateItemExistsAndEnable(reqVO.getProductId())).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException,
                assertThrows(ServiceException.class, () -> workOrderService.updateWorkOrder(reqVO)));
        // 断言：数量没有被修改
        assertEquals(0, new BigDecimal("1").compareTo(workOrderMapper.selectById(id).getQuantity()));
    }

    @Test
    public void testConfirmWorkOrder_success() {
        // mock 数据（两个草稿工单，只确认第一个）
        MesProWorkOrderDO workOrder = insertWorkOrder(MesProWorkOrderStatusEnum.PREPARE);
        MesProWorkOrderDO otherWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.PREPARE);

        // 调用
        workOrderService.confirmWorkOrder(workOrder.getId());
        // 断言：只把状态改成已确认，不记录完成 / 取消时间
        MesProWorkOrderDO dbWorkOrder = workOrderMapper.selectById(workOrder.getId());
        assertEquals(MesProWorkOrderStatusEnum.CONFIRMED.getStatus(), dbWorkOrder.getStatus());
        assertNull(dbWorkOrder.getFinishDate());
        assertNull(dbWorkOrder.getCancelDate());
        // 断言：另一个工单不受影响
        assertWorkOrderUnchanged(otherWorkOrder);
    }

    @Test
    public void testConfirmWorkOrder_notPrepare() {
        // mock 数据（已确认、已完成、已取消的工单各一个）
        MesProWorkOrderDO confirmedWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CONFIRMED);
        MesProWorkOrderDO finishedWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.FINISHED);
        MesProWorkOrderDO canceledWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CANCELED);

        // 调用，并断言异常
        assertServiceException(() -> workOrderService.confirmWorkOrder(confirmedWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_PREPARE);
        assertServiceException(() -> workOrderService.confirmWorkOrder(finishedWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_PREPARE);
        assertServiceException(() -> workOrderService.confirmWorkOrder(canceledWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_PREPARE);
        // 断言：三个工单的状态和时间都没有被修改
        assertWorkOrderUnchanged(confirmedWorkOrder);
        assertWorkOrderUnchanged(finishedWorkOrder);
        assertWorkOrderUnchanged(canceledWorkOrder);
    }

    @Test
    public void testFinishWorkOrder_success() {
        // mock 数据（已确认工单，下面有草稿、已完成、已取消各一个任务）
        MesProWorkOrderDO workOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CONFIRMED);
        MesProTaskDO prepareTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProTaskDO finishedTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.CANCELED);
        // mock 数据（另一个已确认工单，下面有一个草稿任务）
        MesProWorkOrderDO otherWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CONFIRMED);
        MesProTaskDO otherTask = insertTask(otherWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        workOrderService.finishWorkOrder(workOrder.getId());
        // 断言：工单改成已完成，完成时间是本次调用的时间
        MesProWorkOrderDO dbWorkOrder = workOrderMapper.selectById(workOrder.getId());
        assertEquals(MesProWorkOrderStatusEnum.FINISHED.getStatus(), dbWorkOrder.getStatus());
        assertDateInCall(startTime, dbWorkOrder.getFinishDate());
        assertNull(dbWorkOrder.getCancelDate());
        // 断言：工单下未结束的任务级联完成，已结束的任务保持原样
        MesProTaskDO dbPrepareTask = taskMapper.selectById(prepareTask.getId());
        assertEquals(MesProTaskStatusEnum.FINISHED.getStatus(), dbPrepareTask.getStatus());
        assertDateInCall(startTime, dbPrepareTask.getFinishDate());
        assertNull(dbPrepareTask.getCancelDate());
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
        // 断言：另一个工单和它的任务不受影响
        assertWorkOrderUnchanged(otherWorkOrder);
        assertTaskUnchanged(otherTask);
    }

    @Test
    public void testFinishWorkOrder_notConfirmed() {
        // mock 数据（草稿、已完成、已取消的工单各一个，下面都有一个草稿任务）
        MesProWorkOrderDO prepareWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.PREPARE);
        MesProTaskDO prepareWorkOrderTask = insertTask(prepareWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProWorkOrderDO finishedWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.FINISHED);
        MesProTaskDO finishedWorkOrderTask = insertTask(finishedWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProWorkOrderDO canceledWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CANCELED);
        MesProTaskDO canceledWorkOrderTask = insertTask(canceledWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);

        // 调用，并断言异常
        assertServiceException(() -> workOrderService.finishWorkOrder(prepareWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        assertServiceException(() -> workOrderService.finishWorkOrder(finishedWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        assertServiceException(() -> workOrderService.finishWorkOrder(canceledWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：工单和任务都没有被修改
        assertWorkOrderUnchanged(prepareWorkOrder);
        assertWorkOrderUnchanged(finishedWorkOrder);
        assertWorkOrderUnchanged(canceledWorkOrder);
        assertTaskUnchanged(prepareWorkOrderTask);
        assertTaskUnchanged(finishedWorkOrderTask);
        assertTaskUnchanged(canceledWorkOrderTask);
    }

    @Test
    public void testCancelWorkOrder_success() {
        // mock 数据（已确认工单，下面有草稿、已完成、已取消各一个任务）
        MesProWorkOrderDO workOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CONFIRMED);
        MesProTaskDO prepareTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProTaskDO finishedTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.FINISHED);
        MesProTaskDO canceledTask = insertTask(workOrder.getId(), MesProTaskStatusEnum.CANCELED);
        // mock 数据（另一个已确认工单，下面有一个草稿任务）
        MesProWorkOrderDO otherWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CONFIRMED);
        MesProTaskDO otherTask = insertTask(otherWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        workOrderService.cancelWorkOrder(workOrder.getId());
        // 断言：工单改成已取消，取消时间是本次调用的时间
        MesProWorkOrderDO dbWorkOrder = workOrderMapper.selectById(workOrder.getId());
        assertEquals(MesProWorkOrderStatusEnum.CANCELED.getStatus(), dbWorkOrder.getStatus());
        assertDateInCall(startTime, dbWorkOrder.getCancelDate());
        assertNull(dbWorkOrder.getFinishDate());
        // 断言：工单下未结束的任务级联取消，已结束的任务保持原样
        MesProTaskDO dbPrepareTask = taskMapper.selectById(prepareTask.getId());
        assertEquals(MesProTaskStatusEnum.CANCELED.getStatus(), dbPrepareTask.getStatus());
        assertDateInCall(startTime, dbPrepareTask.getCancelDate());
        assertNull(dbPrepareTask.getFinishDate());
        assertTaskUnchanged(finishedTask);
        assertTaskUnchanged(canceledTask);
        // 断言：另一个工单和它的任务不受影响
        assertWorkOrderUnchanged(otherWorkOrder);
        assertTaskUnchanged(otherTask);
    }

    @Test
    public void testCancelWorkOrder_notConfirmed() {
        // mock 数据（草稿、已完成、已取消的工单各一个，下面都有一个草稿任务）
        MesProWorkOrderDO prepareWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.PREPARE);
        MesProTaskDO prepareWorkOrderTask = insertTask(prepareWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProWorkOrderDO finishedWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.FINISHED);
        MesProTaskDO finishedWorkOrderTask = insertTask(finishedWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);
        MesProWorkOrderDO canceledWorkOrder = insertWorkOrder(MesProWorkOrderStatusEnum.CANCELED);
        MesProTaskDO canceledWorkOrderTask = insertTask(canceledWorkOrder.getId(), MesProTaskStatusEnum.PREPARE);

        // 调用，并断言异常
        assertServiceException(() -> workOrderService.cancelWorkOrder(prepareWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        assertServiceException(() -> workOrderService.cancelWorkOrder(finishedWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        assertServiceException(() -> workOrderService.cancelWorkOrder(canceledWorkOrder.getId()),
                PRO_WORK_ORDER_NOT_CONFIRMED);
        // 断言：工单和任务都没有被修改
        assertWorkOrderUnchanged(prepareWorkOrder);
        assertWorkOrderUnchanged(finishedWorkOrder);
        assertWorkOrderUnchanged(canceledWorkOrder);
        assertTaskUnchanged(prepareWorkOrderTask);
        assertTaskUnchanged(finishedWorkOrderTask);
        assertTaskUnchanged(canceledWorkOrderTask);
    }

    /**
     * 构建工单保存请求，除数量外都是合法值
     */
    private static MesProWorkOrderSaveReqVO buildWorkOrderSaveReqVO(String code, String quantity) {
        return new MesProWorkOrderSaveReqVO().setCode(code).setName("生产工单")
                .setType(MesProWorkOrderTypeEnum.SELF.getType())
                .setOrderSourceType(MesProWorkOrderSourceTypeEnum.STORE.getType())
                .setProductId(100L).setQuantity(new BigDecimal(quantity)).setRequestDate(OLD_DATE);
    }

    /**
     * 插入一个工单；已完成的带原完成时间，已取消的带原取消时间
     */
    private MesProWorkOrderDO insertWorkOrder(MesProWorkOrderStatusEnum status) {
        MesProWorkOrderDO workOrder = new MesProWorkOrderDO().setStatus(status.getStatus());
        if (status == MesProWorkOrderStatusEnum.FINISHED) {
            workOrder.setFinishDate(OLD_DATE);
        } else if (status == MesProWorkOrderStatusEnum.CANCELED) {
            workOrder.setCancelDate(OLD_DATE);
        }
        workOrderMapper.insert(workOrder);
        return workOrder;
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
     * 断言工单在数据库里的状态、完成时间、取消时间都和插入时一样
     */
    private void assertWorkOrderUnchanged(MesProWorkOrderDO workOrder) {
        MesProWorkOrderDO dbWorkOrder = workOrderMapper.selectById(workOrder.getId());
        assertEquals(workOrder.getStatus(), dbWorkOrder.getStatus());
        assertEquals(workOrder.getFinishDate(), dbWorkOrder.getFinishDate());
        assertEquals(workOrder.getCancelDate(), dbWorkOrder.getCancelDate());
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
