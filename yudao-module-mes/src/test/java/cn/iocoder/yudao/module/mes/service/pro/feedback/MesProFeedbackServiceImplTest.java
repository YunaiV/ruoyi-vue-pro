package cn.iocoder.yudao.module.mes.service.pro.feedback;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.MesProFeedbackSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productproduce.MesWmProductProduceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productproduce.MesWmProductProduceLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmQualityStatusEnum;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.wm.itemconsume.MesWmItemConsumeService;
import cn.iocoder.yudao.module.mes.service.wm.productproduce.MesWmProductProduceLineService;
import cn.iocoder.yudao.module.mes.service.wm.productproduce.MesWmProductProduceService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FEEDBACK_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FEEDBACK_NOT_UNCHECK;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FEEDBACK_UNCHECK_QUANTITY_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalMatchers.cmpEq;
import static org.mockito.Mockito.*;

/**
 * {@link MesProFeedbackServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesProFeedbackServiceImpl.class)
public class MesProFeedbackServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesProFeedbackServiceImpl feedbackService;

    @Resource
    private MesProFeedbackMapper feedbackMapper;

    @MockitoBean
    private MesProWorkOrderService workOrderService;
    @MockitoBean
    private MesProRouteProcessService routeProcessService;
    @MockitoBean
    private MesMdWorkstationService workstationService;
    @MockitoBean
    private MesProTaskService taskService;
    @MockitoBean
    private MesWmItemConsumeService itemConsumeService;
    @MockitoBean
    private MesWmProductProduceService productProduceService;
    @MockitoBean
    private MesWmProductProduceLineService produceLineService;

    @Test
    public void testCreateFeedback_workstationDisable() {
        // 准备参数
        Long workstationId = randomLongId();
        MesProFeedbackSaveReqVO reqVO = new MesProFeedbackSaveReqVO().setWorkstationId(workstationId);
        // mock 方法（工作站已停用）
        ServiceException disableException = new ServiceException(1, "工作站已停用");
        when(workstationService.validateWorkstationExistsAndEnable(workstationId)).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException,
                assertThrows(ServiceException.class, () -> feedbackService.createFeedback(reqVO)));
        // 断言：没有新增
        assertEquals(0, feedbackMapper.selectCount());
    }

    @Test
    public void testUpdateFeedback_workstationDisable() {
        // mock 数据（草稿状态的报工单，原来就使用该工作站）
        Long workstationId = randomLongId();
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.PREPARE.getStatus());
            o.setWorkstationId(workstationId);
        });
        feedbackMapper.insert(feedback);
        // 准备参数：工作站不变，只改备注
        MesProFeedbackSaveReqVO reqVO = new MesProFeedbackSaveReqVO().setId(feedback.getId())
                .setWorkstationId(workstationId).setRemark("修改备注");
        // mock 方法（工作站已停用）
        ServiceException disableException = new ServiceException(1, "工作站已停用");
        when(workstationService.validateWorkstationExistsAndEnable(workstationId)).thenThrow(disableException);

        // 调用，并断言异常
        assertSame(disableException,
                assertThrows(ServiceException.class, () -> feedbackService.updateFeedback(reqVO)));
        // 断言：备注没有被修改
        assertEquals(feedback.getRemark(), feedbackMapper.selectById(feedback.getId()).getRemark());
    }

    @Test
    public void testUpdateFeedbackWhenIpqcFinish_success_withUnqualified() {
        // 准备参数：各个数量互不相同，传错位置就能被发现
        Long taskId = randomLongId();
        Long workOrderId = randomLongId();
        Long sourceLineId = randomLongId();
        BigDecimal qualifiedQty = BigDecimal.valueOf(80);
        BigDecimal unqualifiedQty = BigDecimal.valueOf(20);
        BigDecimal laborScrapQty = BigDecimal.valueOf(5);
        BigDecimal materialScrapQty = BigDecimal.valueOf(10);
        BigDecimal otherScrapQty = BigDecimal.valueOf(3);
        // mock 数据（待检验状态的报工单，报工数量 100）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.UNCHECK.getStatus());
            o.setTaskId(taskId);
            o.setWorkOrderId(workOrderId);
            o.setFeedbackQuantity(BigDecimal.valueOf(100));
        });
        feedbackMapper.insert(feedback);
        // mock 方法（产出行：合格 80、不合格 20，用于聚合任务的合格 / 不合格数量）
        MesWmProductProduceLineDO qualifiedLine = MesWmProductProduceLineDO.builder()
                .quantity(BigDecimal.valueOf(80))
                .qualityStatus(MesWmQualityStatusEnum.PASS.getStatus())
                .build();
        MesWmProductProduceLineDO unqualifiedLine = MesWmProductProduceLineDO.builder()
                .quantity(BigDecimal.valueOf(20))
                .qualityStatus(MesWmQualityStatusEnum.FAIL.getStatus())
                .build();
        when(produceLineService.getProductProduceLineListByFeedbackId(feedback.getId()))
                .thenReturn(ListUtil.of(qualifiedLine, unqualifiedLine));

        // 调用
        feedbackService.updateFeedbackWhenIpqcFinish(feedback.getId(), sourceLineId,
                qualifiedQty, unqualifiedQty, laborScrapQty, materialScrapQty, otherScrapQty);
        // 断言：1：调用了 splitPendingAndFinishProduce
        verify(productProduceService).splitPendingAndFinishProduce(
                eq(feedback.getId()), eq(sourceLineId), eq(qualifiedQty), eq(unqualifiedQty));
        // 断言 2：报工单状态更新为已完成
        MesProFeedbackDO updatedFeedback = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.FINISHED.getStatus(), updatedFeedback.getStatus());
        // 断言 3：数量回写正确
        assertEquals(0, qualifiedQty.compareTo(updatedFeedback.getQualifiedQuantity()));
        assertEquals(0, unqualifiedQty.compareTo(updatedFeedback.getUnqualifiedQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(updatedFeedback.getUncheckQuantity()));
        assertEquals(0, laborScrapQty.compareTo(updatedFeedback.getLaborScrapQuantity()));
        assertEquals(0, materialScrapQty.compareTo(updatedFeedback.getMaterialScrapQuantity()));
        assertEquals(0, otherScrapQty.compareTo(updatedFeedback.getOtherScrapQuantity()));
        // 断言 4：任务累加「报工 100、合格 80、不合格 20」，工单累加报工 100（数量经过 DB 存取后 scale 会变，所以按数值比较）
        verify(taskService).updateTaskProducedQuantityIncr(eq(taskId),
                cmpEq(BigDecimal.valueOf(100)), cmpEq(BigDecimal.valueOf(80)), cmpEq(BigDecimal.valueOf(20)));
        verify(workOrderService).updateWorkOrderQuantityProducedIncr(eq(workOrderId),
                cmpEq(BigDecimal.valueOf(100)));
    }

    @Test
    public void testUpdateFeedbackWhenIpqcFinish_success_allQualified() {
        // 准备参数
        Long taskId = randomLongId();
        Long workOrderId = randomLongId();
        // mock 数据（待检验状态的报工单，报工数量 50）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.UNCHECK.getStatus());
            o.setTaskId(taskId);
            o.setWorkOrderId(workOrderId);
            o.setFeedbackQuantity(BigDecimal.valueOf(50));
        });
        feedbackMapper.insert(feedback);
        // mock 方法（产出行：全部合格）
        MesWmProductProduceLineDO qualifiedLine = MesWmProductProduceLineDO.builder()
                .quantity(BigDecimal.valueOf(50))
                .qualityStatus(MesWmQualityStatusEnum.PASS.getStatus())
                .build();
        when(produceLineService.getProductProduceLineListByFeedbackId(feedback.getId()))
                .thenReturn(ListUtil.of(qualifiedLine));

        // 调用
        feedbackService.updateFeedbackWhenIpqcFinish(feedback.getId(), randomLongId(),
                BigDecimal.valueOf(50), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        // 断言：1：报工单状态为已完成
        MesProFeedbackDO updatedFeedback = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.FINISHED.getStatus(), updatedFeedback.getStatus());
        // 断言 2：合格品数量正确，不合格品和废品为 0
        assertEquals(0, BigDecimal.valueOf(50).compareTo(updatedFeedback.getQualifiedQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(updatedFeedback.getUnqualifiedQuantity()));
        assertEquals(0, BigDecimal.ZERO.compareTo(updatedFeedback.getLaborScrapQuantity()));
        // 断言 3：任务累加「报工 50、合格 50、不合格 0」，工单累加报工 50
        verify(taskService).updateTaskProducedQuantityIncr(eq(taskId),
                cmpEq(BigDecimal.valueOf(50)), cmpEq(BigDecimal.valueOf(50)), cmpEq(BigDecimal.ZERO));
        verify(workOrderService).updateWorkOrderQuantityProducedIncr(eq(workOrderId),
                cmpEq(BigDecimal.valueOf(50)));
    }

    @Test
    public void testUpdateFeedbackWhenIpqcFinish_feedbackNotExists() {
        // 准备参数：不存在的报工单
        Long feedbackId = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> feedbackService.updateFeedbackWhenIpqcFinish(feedbackId, randomLongId(),
                BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), PRO_FEEDBACK_NOT_EXISTS);
        // 断言：不应该调用任何产出单方法
        verify(productProduceService, never()).splitPendingAndFinishProduce(anyLong(), anyLong(), any(), any());
    }

    @Test
    public void testUpdateFeedbackWhenIpqcFinish_feedbackNotUncheck() {
        // mock 数据（草稿状态的报工单，不是待检验）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.PREPARE.getStatus());
        });
        feedbackMapper.insert(feedback);

        // 调用，并断言异常
        assertServiceException(() -> feedbackService.updateFeedbackWhenIpqcFinish(feedback.getId(), randomLongId(),
                BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), PRO_FEEDBACK_NOT_UNCHECK);
        // 断言：不应该调用任何产出单方法，报工单仍为草稿
        verify(productProduceService, never()).splitPendingAndFinishProduce(anyLong(), anyLong(), any(), any());
        assertEquals(MesProFeedbackStatusEnum.PREPARE.getStatus(),
                feedbackMapper.selectById(feedback.getId()).getStatus());
    }

    @Test
    public void testUpdateFeedbackWhenIpqcFinish_feedbackAlreadyFinished() {
        // mock 数据（已完成状态的报工单，不能再次完成）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.FINISHED.getStatus());
        });
        feedbackMapper.insert(feedback);

        // 调用，并断言异常
        assertServiceException(() -> feedbackService.updateFeedbackWhenIpqcFinish(feedback.getId(), randomLongId(),
                BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), PRO_FEEDBACK_NOT_UNCHECK);
        // 断言：不应该调用任何产出单方法，也不会重复累加任务 / 工单数量
        verify(productProduceService, never()).splitPendingAndFinishProduce(anyLong(), anyLong(), any(), any());
        verify(taskService, never()).updateTaskProducedQuantityIncr(anyLong(), any(), any(), any());
        verify(workOrderService, never()).updateWorkOrderQuantityProducedIncr(anyLong(), any());
    }

    @Test
    public void testApproveFeedback_keyNonCheck_success() {
        // 准备参数
        Long routeId = randomLongId();
        Long processId = randomLongId();
        // mock 数据（审批中的报工单：报工 100、合格 80、不合格 20）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.APPROVING.getStatus());
            o.setFeedbackQuantity(BigDecimal.valueOf(100));
            o.setQualifiedQuantity(BigDecimal.valueOf(80));
            o.setUnqualifiedQuantity(BigDecimal.valueOf(20));
            o.setUncheckQuantity(BigDecimal.ZERO);
            o.setRouteId(routeId);
            o.setProcessId(processId);
        });
        feedbackMapper.insert(feedback);
        // mock 方法（工序配置：关键工序、非质检）
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .routeId(routeId).processId(processId)
                .keyFlag(true).checkFlag(false).build();
        when(routeProcessService.getRouteProcessByRouteIdAndProcessId(routeId, processId))
                .thenReturn(routeProcess);
        // mock 方法（产品产出单）
        MesWmProductProduceDO produce = randomPojo(MesWmProductProduceDO.class);
        when(productProduceService.generateProductProduce(any(), eq(false))).thenReturn(produce);
        // mock 方法（产出行：合格 80、不合格 20，用于聚合任务的合格 / 不合格数量）
        MesWmProductProduceLineDO qualifiedLine = MesWmProductProduceLineDO.builder()
                .quantity(BigDecimal.valueOf(80))
                .qualityStatus(MesWmQualityStatusEnum.PASS.getStatus()).build();
        MesWmProductProduceLineDO unqualifiedLine = MesWmProductProduceLineDO.builder()
                .quantity(BigDecimal.valueOf(20))
                .qualityStatus(MesWmQualityStatusEnum.FAIL.getStatus()).build();
        when(produceLineService.getProductProduceLineListByFeedbackId(feedback.getId()))
                .thenReturn(ListUtil.of(qualifiedLine, unqualifiedLine));

        // 调用
        boolean result = feedbackService.approveFeedback(feedback.getId());
        // 断言：1：返回 true（已完成）
        assertTrue(result);
        // 断言 2：状态为已完成，uncheckQuantity 清零
        MesProFeedbackDO updated = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.FINISHED.getStatus(), updated.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(updated.getUncheckQuantity()));
        // 断言 3：调用了产出单生成 + 入库
        verify(productProduceService).generateProductProduce(any(), eq(false));
        verify(productProduceService).finishProductProduce(produce.getId());
        // 断言 4：任务累加「报工 100、合格 80、不合格 20」，工单累加报工 100
        verify(taskService).updateTaskProducedQuantityIncr(eq(feedback.getTaskId()),
                cmpEq(BigDecimal.valueOf(100)), cmpEq(BigDecimal.valueOf(80)), cmpEq(BigDecimal.valueOf(20)));
        verify(workOrderService).updateWorkOrderQuantityProducedIncr(eq(feedback.getWorkOrderId()),
                cmpEq(BigDecimal.valueOf(100)));
    }

    @Test
    public void testApproveFeedback_keyCheck_enterUncheck() {
        // 准备参数
        Long routeId = randomLongId();
        Long processId = randomLongId();
        // mock 数据（审批中的报工单；质检工序的 uncheckQuantity > 0）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.APPROVING.getStatus());
            o.setFeedbackQuantity(BigDecimal.valueOf(50));
            o.setUncheckQuantity(BigDecimal.valueOf(50));
            o.setRouteId(routeId);
            o.setProcessId(processId);
        });
        feedbackMapper.insert(feedback);
        // mock 方法（工序配置：关键工序、质检）
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .routeId(routeId).processId(processId)
                .keyFlag(true).checkFlag(true).build();
        when(routeProcessService.getRouteProcessByRouteIdAndProcessId(routeId, processId))
                .thenReturn(routeProcess);

        // 调用
        boolean result = feedbackService.approveFeedback(feedback.getId());
        // 断言：1：返回 false（待检验）
        assertFalse(result);
        // 断言 2：状态为待检验
        MesProFeedbackDO updated = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.UNCHECK.getStatus(), updated.getStatus());
        // 断言 3：生成了待检产出单，但没有 finishProductProduce
        verify(productProduceService).generateProductProduce(any(), eq(true));
        verify(productProduceService, never()).finishProductProduce(anyLong());
        // 断言 4：没有更新任务/工单数量（等 IPQC 回调）
        verify(taskService, never()).updateTaskProducedQuantityIncr(anyLong(), any(), any(), any());
        verify(workOrderService, never()).updateWorkOrderQuantityProducedIncr(anyLong(), any());
    }

    @Test
    public void testApproveFeedback_nonKey_directFinish() {
        // 准备参数
        Long routeId = randomLongId();
        Long processId = randomLongId();
        // mock 数据（审批中的报工单）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.APPROVING.getStatus());
            o.setFeedbackQuantity(BigDecimal.valueOf(30));
            o.setUncheckQuantity(BigDecimal.ZERO);
            o.setRouteId(routeId);
            o.setProcessId(processId);
        });
        feedbackMapper.insert(feedback);
        // mock 方法（工序配置：非关键工序、非质检）
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .routeId(routeId).processId(processId)
                .keyFlag(false).checkFlag(false).build();
        when(routeProcessService.getRouteProcessByRouteIdAndProcessId(routeId, processId))
                .thenReturn(routeProcess);

        // 调用
        boolean result = feedbackService.approveFeedback(feedback.getId());
        // 断言：1：返回 true（已完成）
        assertTrue(result);
        // 断言 2：状态为已完成
        MesProFeedbackDO updated = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.FINISHED.getStatus(), updated.getStatus());
        // 断言 3：不生成产出单，不更新任务/工单
        verify(productProduceService, never()).generateProductProduce(any(), anyBoolean());
        verify(taskService, never()).updateTaskProducedQuantityIncr(anyLong(), any(), any(), any());
        verify(workOrderService, never()).updateWorkOrderQuantityProducedIncr(anyLong(), any());
    }

    @Test
    public void testApproveFeedback_nonCheck_uncheckQuantityReject() {
        // 准备参数
        Long routeId = randomLongId();
        Long processId = randomLongId();
        // mock 数据（审批中的报工单；非质检工序不应有待检数量，这里是异常数据）
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.APPROVING.getStatus());
            o.setFeedbackQuantity(BigDecimal.valueOf(10));
            o.setUncheckQuantity(BigDecimal.valueOf(10));
            o.setRouteId(routeId);
            o.setProcessId(processId);
        });
        feedbackMapper.insert(feedback);
        // mock 方法（工序配置：关键工序、非质检）
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .routeId(routeId).processId(processId)
                .keyFlag(true).checkFlag(false).build();
        when(routeProcessService.getRouteProcessByRouteIdAndProcessId(routeId, processId))
                .thenReturn(routeProcess);

        // 调用，并断言异常（错误信息里带 DB 取出的待检数量，scale 不固定，所以只比较错误码）
        assertServiceExceptionCode(() -> feedbackService.approveFeedback(feedback.getId()),
                PRO_FEEDBACK_UNCHECK_QUANTITY_EXISTS);
        // 断言：不应该执行任何后续操作，报工单仍为审批中
        verify(productProduceService, never()).generateProductProduce(any(), anyBoolean());
        verify(itemConsumeService, never()).generateItemConsume(any());
        assertEquals(MesProFeedbackStatusEnum.APPROVING.getStatus(),
                feedbackMapper.selectById(feedback.getId()).getStatus());
    }

    @Test
    public void testApproveFeedback_nonKeyCheck_directFinishAndCleanUncheck() {
        // 准备参数
        Long routeId = randomLongId();
        Long processId = randomLongId();
        // mock 数据（审批中的报工单；非关键 + 质检工序，uncheckQuantity > 0）
        // 应放行（checkFlag=true 不拦截 uncheckQuantity），直接完结并清零 uncheckQuantity
        MesProFeedbackDO feedback = randomPojo(MesProFeedbackDO.class, o -> {
            o.setStatus(MesProFeedbackStatusEnum.APPROVING.getStatus());
            o.setFeedbackQuantity(BigDecimal.valueOf(20));
            o.setUncheckQuantity(BigDecimal.valueOf(20));
            o.setRouteId(routeId);
            o.setProcessId(processId);
        });
        feedbackMapper.insert(feedback);
        // mock 方法（工序配置：非关键工序、质检）
        MesProRouteProcessDO routeProcess = MesProRouteProcessDO.builder()
                .routeId(routeId).processId(processId)
                .keyFlag(false).checkFlag(true).build();
        when(routeProcessService.getRouteProcessByRouteIdAndProcessId(routeId, processId))
                .thenReturn(routeProcess);

        // 调用
        boolean result = feedbackService.approveFeedback(feedback.getId());
        // 断言：1：返回 true（直接完成，不走 UNCHECK）
        assertTrue(result);
        // 断言 2：状态为已完成，uncheckQuantity 被清零
        MesProFeedbackDO updated = feedbackMapper.selectById(feedback.getId());
        assertEquals(MesProFeedbackStatusEnum.FINISHED.getStatus(), updated.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(updated.getUncheckQuantity()));
        // 断言 3：非关键工序不生成产出单
        verify(productProduceService, never()).generateProductProduce(any(), anyBoolean());
    }

}
