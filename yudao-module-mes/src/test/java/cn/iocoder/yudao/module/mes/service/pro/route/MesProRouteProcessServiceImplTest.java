package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.process.MesProRouteProcessSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.service.pro.process.MesProProcessService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_IS_ENABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PROCESS_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_PROCESS_SORT_DUPLICATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * {@link MesProRouteProcessServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesProRouteProcessServiceImpl.class)
public class MesProRouteProcessServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesProRouteProcessServiceImpl routeProcessService;

    @Resource
    private MesProRouteProcessMapper routeProcessMapper;

    @MockitoBean
    private MesProRouteProductService routeProductService;
    @MockitoBean
    private MesProProcessService processService;
    @MockitoBean
    private MesProRouteService routeService;

    @Test
    public void testUpdateRouteProcess_keepRoute() {
        // mock 数据（工艺路线 1 有两道工序）
        MesProRouteProcessDO dbRouteProcess = insertRouteProcess(1L, 11L, 1, false);
        MesProRouteProcessDO nextRouteProcess = insertRouteProcess(1L, 12L, 2, false);
        // mock 数据（工艺路线 2 的工序，序号、工序、关键工序都和本次修改相同）
        MesProRouteProcessDO otherRouteProcess = insertRouteProcess(2L, 13L, 3, true);
        // 准备参数：传入工艺路线 2，并排到原路线的最后
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO().setId(dbRouteProcess.getId())
                .setRouteId(2L).setProcessId(13L).setSort(3).setKeyFlag(true);

        // 调用
        routeProcessService.updateRouteProcess(reqVO);
        // 断言：按原工艺路线校验
        verify(routeService).validateRouteNotEnable(1L);
        verify(routeService).validateRouteExists(1L);
        // 断言：校验的是新工序
        verify(processService).validateProcessExists(13L);
        // 断言：工艺路线不变，其它字段已更新
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectById(dbRouteProcess.getId());
        assertEquals(1L, routeProcess.getRouteId());
        assertEquals(13L, routeProcess.getProcessId());
        assertEquals(3, routeProcess.getSort());
        assertTrue(routeProcess.getKeyFlag());
        // 断言：重建的是原工艺路线的工序链
        assertEquals(13L, routeProcessMapper.selectById(nextRouteProcess.getId()).getNextProcessId());
        // 断言：工艺路线 2 仍只有自己的工序
        assertEquals(1, routeProcessMapper.selectListByRouteId(2L).size());
        assertEquals(otherRouteProcess.getId(), routeProcessMapper.selectListByRouteId(2L).get(0).getId());
    }

    @Test
    public void testUpdateRouteProcess_routeEnable() {
        // mock 数据（工序属于工艺路线 1）
        MesProRouteProcessDO dbRouteProcess = insertRouteProcess(1L, 11L, 1, false);
        // 准备参数：传入另一条未启用的工艺路线
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO().setId(dbRouteProcess.getId())
                .setRouteId(2L).setProcessId(13L).setSort(3);
        // mock 方法（原工艺路线已启用）
        doThrow(exception(PRO_ROUTE_IS_ENABLE)).when(routeService).validateRouteNotEnable(1L);

        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.updateRouteProcess(reqVO), PRO_ROUTE_IS_ENABLE);
        // 断言：工序未被修改
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectById(dbRouteProcess.getId());
        assertEquals(1L, routeProcess.getRouteId());
        assertEquals(11L, routeProcess.getProcessId());
        assertEquals(1, routeProcess.getSort());
    }

    @Test
    public void testUpdateRouteProcess_sortDuplicate() {
        // mock 数据（工艺路线 1 有两道工序，序号 2 已被占用）
        MesProRouteProcessDO dbRouteProcess = insertRouteProcess(1L, 11L, 1, false);
        insertRouteProcess(1L, 12L, 2, false);
        // 准备参数：传入没有工序的工艺路线 2，序号与原路线的另一道工序重复
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO().setId(dbRouteProcess.getId())
                .setRouteId(2L).setProcessId(11L).setSort(2);

        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.updateRouteProcess(reqVO), PRO_ROUTE_PROCESS_SORT_DUPLICATE);
        // 断言：工序未被修改
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectById(dbRouteProcess.getId());
        assertEquals(1L, routeProcess.getRouteId());
        assertEquals(1, routeProcess.getSort());
    }

    @Test
    public void testCreateRouteProcess_processNotExists() {
        // 准备参数
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO()
                .setRouteId(1L).setProcessId(99L).setSort(1).setKeyFlag(false);
        // mock 方法（引用的工序不存在）
        doThrow(exception(PRO_PROCESS_NOT_EXISTS)).when(processService).validateProcessExists(99L);

        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.createRouteProcess(reqVO), PRO_PROCESS_NOT_EXISTS);
        // 断言：未新增工艺路线工序
        assertTrue(routeProcessMapper.selectListByRouteId(1L).isEmpty());
    }

    @Test
    public void testUpdateRouteProcess_processNotExists() {
        // mock 数据
        MesProRouteProcessDO dbRouteProcess = insertRouteProcess(1L, 11L, 1, false);
        // 准备参数
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO().setId(dbRouteProcess.getId())
                .setRouteId(1L).setProcessId(99L).setSort(2);
        // mock 方法（引用的工序不存在）
        doThrow(exception(PRO_PROCESS_NOT_EXISTS)).when(processService).validateProcessExists(99L);

        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.updateRouteProcess(reqVO), PRO_PROCESS_NOT_EXISTS);
        // 断言：工序未被修改
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectById(dbRouteProcess.getId());
        assertEquals(11L, routeProcess.getProcessId());
        assertEquals(1, routeProcess.getSort());
    }

    @Test
    public void testUpdateRouteProcess_notExists() {
        // 准备参数（工艺路线工序不存在）
        MesProRouteProcessSaveReqVO reqVO = new MesProRouteProcessSaveReqVO().setId(-1L)
                .setRouteId(1L).setProcessId(11L).setSort(1);

        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.updateRouteProcess(reqVO), PRO_ROUTE_PROCESS_NOT_EXISTS);
    }

    @Test
    public void testDeleteRouteProcess_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> routeProcessService.deleteRouteProcess(-1L), PRO_ROUTE_PROCESS_NOT_EXISTS);
    }

    private MesProRouteProcessDO insertRouteProcess(Long routeId, Long processId, Integer sort, Boolean keyFlag) {
        MesProRouteProcessDO routeProcess = new MesProRouteProcessDO().setRouteId(routeId).setProcessId(processId)
                .setSort(sort).setKeyFlag(keyFlag);
        routeProcessMapper.insert(routeProcess);
        return routeProcess;
    }

}
