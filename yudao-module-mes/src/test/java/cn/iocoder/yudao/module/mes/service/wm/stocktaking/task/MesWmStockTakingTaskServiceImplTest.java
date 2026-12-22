package cn.iocoder.yudao.module.mes.service.wm.stocktaking.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.stocktaking.task.vo.MesWmStockTakingTaskSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.stocktaking.task.MesWmStockTakingTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.stocktaking.task.MesWmStockTakingTaskLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.stocktaking.task.MesWmStockTakingTaskMapper;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmStockTakingTaskStatusEnum;
import cn.iocoder.yudao.module.mes.service.wm.materialstock.MesWmMaterialStockService;
import cn.iocoder.yudao.module.mes.service.wm.stocktaking.plan.MesWmStockTakingPlanService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_PLAN_NOT_ENABLED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_CANNOT_CANCEL;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_NOT_APPROVING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_STOCK_TAKING_TASK_NO_LINE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmStockTakingTaskServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmStockTakingTaskServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmStockTakingTaskServiceImpl stockTakingTaskService;

    @Mock
    private MesWmStockTakingTaskMapper stockTakingTaskMapper;
    @Mock
    private MesWmMaterialStockService materialStockService;
    @Mock
    private MesWmStockTakingPlanService stockTakingPlanService;
    @Mock
    private MesWmStockTakingTaskLineService stockTakingTaskLineService;
    @Mock
    private MesWmStockTakingTaskResultService stockTakingTaskResultService;
    @Mock
    private AdminUserApi adminUserApi;

    @Captor
    private ArgumentCaptor<Collection<Long>> materialStockIdsCaptor;

    @Test
    public void testCreateStockTakingTask_withPlan() {
        // 准备参数（按方案生成、开启冻结）
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setCode("ST001");
        reqVO.setUserId(101L);
        reqVO.setPlanId(201L);
        reqVO.setFrozen(true);
        // mock 方法（编码未被占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(null);
        // mock 方法（插入后分配编号 1）
        when(stockTakingTaskMapper.insert(any(MesWmStockTakingTaskDO.class))).thenAnswer(invocation -> {
            ((MesWmStockTakingTaskDO) invocation.getArgument(0)).setId(1L);
            return 1;
        });

        // 调用
        Long id = stockTakingTaskService.createStockTakingTask(reqVO);
        // 断言：校验盘点人、方案可用
        verify(adminUserApi).validateUser(eq(101L));
        verify(stockTakingPlanService).validateStockTakingPlanEnabled(eq(201L));
        // 断言：以草稿状态插入
        assertEquals(1L, id);
        ArgumentCaptor<MesWmStockTakingTaskDO> insertCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).insert(insertCaptor.capture());
        MesWmStockTakingTaskDO task = insertCaptor.getValue();
        assertEquals("ST001", task.getCode());
        assertEquals(101L, task.getUserId());
        assertEquals(201L, task.getPlanId());
        assertTrue(task.getFrozen());
        assertEquals(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus(), task.getStatus());
        // 断言：按方案生成新建任务的盘点行，创建时不冻结库存
        verify(stockTakingTaskLineService).generateStockTakingLines(eq(task), eq(true));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testCreateStockTakingTask_withoutPlan() {
        // 准备参数（不选方案，手工维护盘点行）
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setCode("ST001");
        reqVO.setUserId(101L);
        // mock 方法（编码未被占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(null);

        // 调用
        stockTakingTaskService.createStockTakingTask(reqVO);
        // 断言：插入任务，但不校验方案、不生成盘点行
        verify(stockTakingTaskMapper).insert(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingPlanService, never()).validateStockTakingPlanEnabled(anyLong());
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testCreateStockTakingTask_codeDuplicate() {
        // 准备参数
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setCode("ST001");
        reqVO.setUserId(101L);
        reqVO.setPlanId(201L);
        // mock 方法（编码已被任务 2 占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(MesWmStockTakingTaskDO.builder().id(2L).code("ST001").build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.createStockTakingTask(reqVO), WM_STOCK_TAKING_TASK_CODE_DUPLICATE);
        // 断言：不再校验盘点人，不插入、不生成盘点行
        verify(adminUserApi, never()).validateUser(anyLong());
        verify(stockTakingTaskMapper, never()).insert(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testCreateStockTakingTask_userNotExists() {
        // 准备参数
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setCode("ST001");
        reqVO.setUserId(101L);
        reqVO.setPlanId(201L);
        // mock 方法（编码未被占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(null);
        // mock 方法（盘点人不存在）
        when(adminUserApi.validateUser(eq(101L))).thenThrow(exception(USER_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.createStockTakingTask(reqVO), USER_NOT_EXISTS);
        // 断言：不再校验方案，不插入、不生成盘点行
        verify(stockTakingPlanService, never()).validateStockTakingPlanEnabled(anyLong());
        verify(stockTakingTaskMapper, never()).insert(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testCreateStockTakingTask_planNotEnabled() {
        // 准备参数
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setCode("ST001");
        reqVO.setUserId(101L);
        reqVO.setPlanId(201L);
        // mock 方法（编码未被占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(null);
        // mock 方法（方案未启用）
        when(stockTakingPlanService.validateStockTakingPlanEnabled(eq(201L))).thenThrow(exception(WM_STOCK_TAKING_PLAN_NOT_ENABLED));

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.createStockTakingTask(reqVO), WM_STOCK_TAKING_PLAN_NOT_ENABLED);
        // 断言：不插入、不生成盘点行
        verify(stockTakingTaskMapper, never()).insert(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testUpdateStockTakingTask_withPlan() {
        // 准备参数（更换方案）
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("ST001");
        reqVO.setUserId(102L);
        reqVO.setPlanId(202L);
        // mock 方法（草稿任务）
        when(stockTakingTaskMapper.selectById(eq(1L))).thenReturn(MesWmStockTakingTaskDO.builder().id(1L).code("ST001")
                .planId(201L).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码由本任务占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(MesWmStockTakingTaskDO.builder().id(1L).code("ST001").build());

        // 调用
        stockTakingTaskService.updateStockTakingTask(reqVO);
        // 断言：校验盘点人、方案可用
        verify(adminUserApi).validateUser(eq(102L));
        verify(stockTakingPlanService).validateStockTakingPlanEnabled(eq(202L));
        // 断言：更新任务
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(102L, updateCaptor.getValue().getUserId());
        assertEquals(202L, updateCaptor.getValue().getPlanId());
        // 断言：按新方案重新生成盘点行
        verify(stockTakingTaskLineService).generateStockTakingLines(eq(updateCaptor.getValue()), eq(false));
    }

    @Test
    public void testUpdateStockTakingTask_withoutPlan() {
        // 准备参数（不选方案）
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("ST001");
        reqVO.setUserId(102L);
        // mock 方法（草稿任务）
        when(stockTakingTaskMapper.selectById(eq(1L))).thenReturn(MesWmStockTakingTaskDO.builder().id(1L).code("ST001")
                .status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（编码未被占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST001"))).thenReturn(null);

        // 调用
        stockTakingTaskService.updateStockTakingTask(reqVO);
        // 断言：更新任务，但不校验方案、不重新生成盘点行
        verify(stockTakingTaskMapper).updateById(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingPlanService, never()).validateStockTakingPlanEnabled(anyLong());
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testUpdateStockTakingTask_notPrepare() {
        // 准备参数
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("ST001");
        reqVO.setUserId(102L);
        reqVO.setPlanId(202L);
        // mock 方法（盘点中的任务）
        when(stockTakingTaskMapper.selectById(eq(1L))).thenReturn(MesWmStockTakingTaskDO.builder().id(1L).code("ST001")
                .status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.updateStockTakingTask(reqVO), WM_STOCK_TAKING_TASK_NOT_PREPARE);
        // 断言：不校验关联数据，不更新、不重新生成盘点行
        verify(stockTakingTaskMapper, never()).selectByCode(anyString());
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(stockTakingTaskLineService, never()).generateStockTakingLines(any(), anyBoolean());
    }

    @Test
    public void testUpdateStockTakingTask_codeDuplicate() {
        // 准备参数
        MesWmStockTakingTaskSaveReqVO reqVO = new MesWmStockTakingTaskSaveReqVO();
        reqVO.setId(1L);
        reqVO.setCode("ST002");
        reqVO.setUserId(102L);
        // mock 方法（草稿任务）
        when(stockTakingTaskMapper.selectById(eq(1L))).thenReturn(MesWmStockTakingTaskDO.builder().id(1L).code("ST001")
                .status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（新编码已被任务 2 占用）
        when(stockTakingTaskMapper.selectByCode(eq("ST002"))).thenReturn(MesWmStockTakingTaskDO.builder().id(2L).code("ST002").build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.updateStockTakingTask(reqVO), WM_STOCK_TAKING_TASK_CODE_DUPLICATE);
        // 断言：不校验盘点人，不更新
        verify(adminUserApi, never()).validateUser(anyLong());
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
    }

    @Test
    public void testDeleteStockTakingTask_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（草稿任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());

        // 调用
        stockTakingTaskService.deleteStockTakingTask(id);
        // 断言：级联删除盘点结果、盘点行和任务
        verify(stockTakingTaskResultService).deleteStockTakingTaskResultByTaskId(eq(id));
        verify(stockTakingTaskLineService).deleteStockTakingTaskLineByTaskId(eq(id));
        verify(stockTakingTaskMapper).deleteById(eq(id));
    }

    @Test
    public void testDeleteStockTakingTask_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已完成的任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").status(MesWmStockTakingTaskStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.deleteStockTakingTask(id), WM_STOCK_TAKING_TASK_NOT_PREPARE);
        // 断言：不删除任何数据
        verify(stockTakingTaskResultService, never()).deleteStockTakingTaskResultByTaskId(anyLong());
        verify(stockTakingTaskLineService, never()).deleteStockTakingTaskLineByTaskId(anyLong());
        verify(stockTakingTaskMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testSubmitStockTakingTask_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.submitStockTakingTask(1L), WM_STOCK_TAKING_TASK_NOT_EXISTS);
        // 断言：不查询盘点行、不改状态、不冻结
        verify(stockTakingTaskLineService, never()).getStockTakingTaskLineListByTaskId(anyLong());
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testSubmitStockTakingTask_notPrepare() {
        // 准备参数
        Long id = 1L;
        // mock 方法（已在盘点中的任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.submitStockTakingTask(id), WM_STOCK_TAKING_TASK_NOT_PREPARE);
        // 断言：不查询盘点行、不改状态、不重复冻结
        verify(stockTakingTaskLineService, never()).getStockTakingTaskLineListByTaskId(anyLong());
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testSubmitStockTakingTask_noLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的草稿任务，没有盘点行）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        when(stockTakingTaskLineService.getStockTakingTaskLineListByTaskId(eq(id))).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.submitStockTakingTask(id), WM_STOCK_TAKING_TASK_NO_LINE);
        // 断言：保持草稿，不冻结
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testSubmitStockTakingTask_frozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的草稿任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        // mock 方法（行 12 是手工新增的盘点行，没有关联库存台账）
        mockTaskLines(id);

        // 调用
        stockTakingTaskService.submitStockTakingTask(id);
        // 断言：进入盘点中状态
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：只冻结关联了库存台账的行
        verify(materialStockService).updateMaterialStockListFrozen(materialStockIdsCaptor.capture(), eq(true));
        assertEquals(Arrays.asList(31L, 33L), materialStockIdsCaptor.getValue());
    }

    @Test
    public void testSubmitStockTakingTask_notFrozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（未开启冻结的草稿任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(false).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());
        mockTaskLines(id);

        // 调用
        stockTakingTaskService.submitStockTakingTask(id);
        // 断言：进入盘点中状态，但不冻结库存
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus(), updateCaptor.getValue().getStatus());
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testFinishStockTakingTask_notApproving() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结但仍是草稿的任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.finishStockTakingTask(id), WM_STOCK_TAKING_TASK_NOT_APPROVING);
        // 断言：不改状态、不解冻
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testFinishStockTakingTask_frozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的盘点中任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build());
        mockTaskLines(id);

        // 调用
        stockTakingTaskService.finishStockTakingTask(id);
        // 断言：变为已完成
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(MesWmStockTakingTaskStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：解冻关联了库存台账的行
        verify(materialStockService).updateMaterialStockListFrozen(materialStockIdsCaptor.capture(), eq(false));
        assertEquals(Arrays.asList(31L, 33L), materialStockIdsCaptor.getValue());
    }

    @Test
    public void testFinishStockTakingTask_frozenWithoutLine() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的盘点中任务，盘点行已被清空）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build());
        when(stockTakingTaskLineService.getStockTakingTaskLineListByTaskId(eq(id))).thenReturn(Collections.emptyList());

        // 调用
        stockTakingTaskService.finishStockTakingTask(id);
        // 断言：变为已完成，没有可解冻的台账时不调用解冻
        verify(stockTakingTaskMapper).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testFinishStockTakingTask_notFrozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（未开启冻结的盘点中任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build());

        // 调用
        stockTakingTaskService.finishStockTakingTask(id);
        // 断言：变为已完成，不查询盘点行、不解冻
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(MesWmStockTakingTaskStatusEnum.FINISHED.getStatus(), updateCaptor.getValue().getStatus());
        verify(stockTakingTaskLineService, never()).getStockTakingTaskLineListByTaskId(anyLong());
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testCancelStockTakingTask_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.cancelStockTakingTask(1L), WM_STOCK_TAKING_TASK_NOT_EXISTS);
        // 断言：不改状态、不解冻
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testCancelStockTakingTask_finished() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的已完成任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.FINISHED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.cancelStockTakingTask(id), WM_STOCK_TAKING_TASK_CANNOT_CANCEL);
        // 断言：不改状态、不解冻
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testCancelStockTakingTask_canceled() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的已取消任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.CANCELED.getStatus()).build());

        // 调用，并断言异常
        assertServiceException(() -> stockTakingTaskService.cancelStockTakingTask(id), WM_STOCK_TAKING_TASK_CANNOT_CANCEL);
        // 断言：不改状态、不重复解冻
        verify(stockTakingTaskMapper, never()).updateById(any(MesWmStockTakingTaskDO.class));
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    @Test
    public void testCancelStockTakingTask_frozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（开启冻结的盘点中任务）
        MesWmStockTakingTaskDO task = MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(true).status(MesWmStockTakingTaskStatusEnum.APPROVING.getStatus()).build();
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(task);
        mockTaskLines(id);

        // 调用
        stockTakingTaskService.cancelStockTakingTask(id);
        // 断言：变为已取消
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertSame(task, updateCaptor.getValue());
        assertEquals(MesWmStockTakingTaskStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        // 断言：解冻关联了库存台账的行
        verify(materialStockService).updateMaterialStockListFrozen(materialStockIdsCaptor.capture(), eq(false));
        assertEquals(Arrays.asList(31L, 33L), materialStockIdsCaptor.getValue());
    }

    @Test
    public void testCancelStockTakingTask_notFrozen() {
        // 准备参数
        Long id = 1L;
        // mock 方法（未开启冻结的草稿任务）
        when(stockTakingTaskMapper.selectById(eq(id))).thenReturn(MesWmStockTakingTaskDO.builder()
                .id(id).code("ST001").frozen(false).status(MesWmStockTakingTaskStatusEnum.PREPARE.getStatus()).build());

        // 调用
        stockTakingTaskService.cancelStockTakingTask(id);
        // 断言：变为已取消，不查询盘点行、不解冻
        ArgumentCaptor<MesWmStockTakingTaskDO> updateCaptor = ArgumentCaptor.forClass(MesWmStockTakingTaskDO.class);
        verify(stockTakingTaskMapper).updateById(updateCaptor.capture());
        assertEquals(MesWmStockTakingTaskStatusEnum.CANCELED.getStatus(), updateCaptor.getValue().getStatus());
        verify(stockTakingTaskLineService, never()).getStockTakingTaskLineListByTaskId(anyLong());
        verify(materialStockService, never()).updateMaterialStockListFrozen(anyCollection(), anyBoolean());
    }

    /**
     * 打桩任务的三条盘点行：行 11、13 分别关联库存台账 31、33，行 12 没有关联台账
     *
     * @param taskId 盘点任务编号
     */
    private void mockTaskLines(Long taskId) {
        when(stockTakingTaskLineService.getStockTakingTaskLineListByTaskId(eq(taskId))).thenReturn(Arrays.asList(
                MesWmStockTakingTaskLineDO.builder().id(11L).taskId(taskId).materialStockId(31L).build(),
                MesWmStockTakingTaskLineDO.builder().id(12L).taskId(taskId).build(),
                MesWmStockTakingTaskLineDO.builder().id(13L).taskId(taskId).materialStockId(33L).build()));
    }

}
