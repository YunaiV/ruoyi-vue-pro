package cn.iocoder.yudao.module.mes.dal.mysql.pro.task;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.task.vo.MesProTaskPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.task.MesProTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link MesProTaskMapper#selectPage(MesProTaskPageReqVO)} 的单元测试
 *
 * @author 芋道源码
 */
public class MesProTaskMapperTest extends BaseDbUnitTest {

    @Resource
    private MesProTaskMapper taskMapper;

    @Resource
    private MesProRouteProcessMapper routeProcessMapper;

    /**
     * 创建 Task 时统一设置 BigDecimal 字段为 2 位小数，避免 H2 decimal(14,2) 精度不匹配
     */
    private MesProTaskDO createTaskPojo(Consumer<MesProTaskDO> consumer) {
        return randomPojo(MesProTaskDO.class, o -> {
            o.setQuantity(new BigDecimal("10.00"));
            o.setProducedQuantity(new BigDecimal("5.00"));
            o.setQualifyQuantity(new BigDecimal("4.00"));
            o.setUnqualifyQuantity(new BigDecimal("1.00"));
            o.setChangedQuantity(new BigDecimal("0.00"));
            consumer.accept(o);
        });
    }

    @Test
    public void testSelectPage_byCode() {
        // mock 数据
        MesProTaskDO matchTask = createTaskPojo(o -> {
            o.setCode("PT202501010001");
            o.setStatus(0);
        });
        taskMapper.insert(matchTask);
        taskMapper.insert(cloneIgnoreId(matchTask, o -> o.setCode("OTHER_CODE")));
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setCode("PT2025");

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(matchTask, result.getList().get(0));
    }

    @Test
    public void testSelectPage_byName() {
        // mock 数据
        MesProTaskDO matchTask = createTaskPojo(o -> {
            o.setName("注塑任务-A");
            o.setStatus(0);
        });
        taskMapper.insert(matchTask);
        taskMapper.insert(cloneIgnoreId(matchTask, o -> o.setName("OTHER_NAME")));
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setName("注塑");

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(matchTask, result.getList().get(0));
    }

    @Test
    public void testSelectPage_byWorkOrderId() {
        // mock 数据
        MesProTaskDO matchTask = createTaskPojo(o -> {
            o.setWorkOrderId(100L);
            o.setStatus(0);
        });
        taskMapper.insert(matchTask);
        taskMapper.insert(cloneIgnoreId(matchTask, o -> o.setWorkOrderId(999L)));
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setWorkOrderId(100L);

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(matchTask, result.getList().get(0));
    }

    @Test
    public void testSelectPage_byStatus() {
        // mock 数据
        MesProTaskDO matchTask = createTaskPojo(o -> o.setStatus(1));
        taskMapper.insert(matchTask);
        taskMapper.insert(cloneIgnoreId(matchTask, o -> o.setStatus(2)));
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setStatus(1);

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(matchTask, result.getList().get(0));
    }

    @Test
    public void testSelectPage_byStatuses() {
        // mock 数据
        MesProTaskDO task1 = createTaskPojo(o -> o.setStatus(1));
        MesProTaskDO task2 = createTaskPojo(o -> o.setStatus(2));
        MesProTaskDO task3 = createTaskPojo(o -> o.setStatus(3));
        taskMapper.insert(task1);
        taskMapper.insert(task2);
        taskMapper.insert(task3);
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setStatuses(ListUtil.of(1, 2));

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(2, result.getTotal());
        assertEquals(2, result.getList().size());
        assertEquals(new HashSet<>(Arrays.asList(task1.getId(), task2.getId())),
                convertSet(result.getList(), MesProTaskDO::getId));
    }

    @Test
    public void testSelectPage_noFilter() {
        // mock 数据
        MesProTaskDO task1 = createTaskPojo(o -> o.setStatus(0));
        MesProTaskDO task2 = createTaskPojo(o -> o.setStatus(1));
        taskMapper.insert(task1);
        taskMapper.insert(task2);
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(2, result.getTotal());
        assertEquals(2, result.getList().size());
        assertEquals(new HashSet<>(Arrays.asList(task1.getId(), task2.getId())),
                convertSet(result.getList(), MesProTaskDO::getId));
    }

    @Test
    public void testSelectPage_checkFlagTrue() {
        // mock 数据（任务）
        Long routeId = 10L;
        Long processId1 = 100L;
        Long processId2 = 200L;
        MesProTaskDO task1 = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId1);
            o.setStatus(0);
        });
        MesProTaskDO task2 = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId2);
            o.setStatus(0);
        });
        taskMapper.insert(task1);
        taskMapper.insert(task2);
        // mock 数据（工艺路线工序）
        routeProcessMapper.insert(randomPojo(MesProRouteProcessDO.class, o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId1);
            o.setCheckFlag(true);
        }));
        routeProcessMapper.insert(randomPojo(MesProRouteProcessDO.class, o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId2);
            o.setCheckFlag(false);
        }));
        // 准备参数：checkFlag = true，只返回 task1
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setCheckFlag(true);

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(task1, result.getList().get(0));
    }

    @Test
    public void testSelectPage_checkFlagFalse() {
        // mock 数据（任务）
        Long routeId = 20L;
        Long processId1 = 300L;
        Long processId2 = 400L;
        MesProTaskDO task1 = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId1);
            o.setStatus(0);
        });
        MesProTaskDO task2 = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId2);
            o.setStatus(0);
        });
        taskMapper.insert(task1);
        taskMapper.insert(task2);
        // mock 数据（工艺路线工序）
        routeProcessMapper.insert(randomPojo(MesProRouteProcessDO.class, o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId1);
            o.setCheckFlag(true);
        }));
        routeProcessMapper.insert(randomPojo(MesProRouteProcessDO.class, o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId2);
            o.setCheckFlag(false);
        }));
        // 准备参数：checkFlag = false，只返回 task2
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setCheckFlag(false);

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(task2, result.getList().get(0));
    }

    @Test
    public void testSelectPage_checkFlagWithOtherFilter() {
        // mock 数据（任务）
        Long routeId = 30L;
        Long processId = 500L;
        MesProTaskDO taskMatch = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId);
            o.setCode("PT-MATCH-001");
            o.setStatus(0);
        });
        MesProTaskDO taskNoMatch = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId);
            o.setCode("OTHER-CODE");
            o.setStatus(0);
        });
        taskMapper.insert(taskMatch);
        taskMapper.insert(taskNoMatch);
        // mock 数据（工艺路线工序）
        routeProcessMapper.insert(randomPojo(MesProRouteProcessDO.class, o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId);
            o.setCheckFlag(true);
        }));
        // 准备参数：checkFlag=true 且 code like 'PT-MATCH'
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();
        reqVO.setCheckFlag(true);
        reqVO.setCode("PT-MATCH");

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(taskMatch, result.getList().get(0));
    }

    @Test
    public void testSelectPage_checkFlagNull_noJoin() {
        // mock 数据
        Long routeId = 40L;
        Long processId = 600L;
        MesProTaskDO task = createTaskPojo(o -> {
            o.setRouteId(routeId);
            o.setProcessId(processId);
            o.setStatus(0);
        });
        taskMapper.insert(task);
        // 准备参数
        MesProTaskPageReqVO reqVO = new MesProTaskPageReqVO();

        // 调用
        PageResult<MesProTaskDO> result = taskMapper.selectPage(reqVO);
        // 断言
        assertEquals(1, result.getTotal());
        assertPojoEquals(task, result.getList().get(0));
    }

}
