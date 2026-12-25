package cn.iocoder.yudao.module.mes.service.pro.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.task.vo.MesProTaskIssueSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.task.MesProTaskIssueDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.task.MesProTaskIssueMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesProTaskIssueServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesProTaskIssueServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesProTaskIssueServiceImpl taskIssueService;

    @Mock
    private MesProTaskIssueMapper taskIssueMapper;
    @Mock
    private MesProTaskService taskService;
    @Mock
    private MesMdItemService itemService;

    @Test
    public void testCreateTaskIssue_success() {
        // 准备参数
        MesProTaskIssueSaveReqVO reqVO = new MesProTaskIssueSaveReqVO()
                .setTaskId(1L).setSourceDocId(3L).setItemId(2L);

        // 调用
        taskIssueService.createTaskIssue(reqVO);
        // 断言
        verify(taskService).validateTaskExists(1L);
        verify(itemService).validateItemExistsAndEnable(2L);
        verify(taskIssueMapper).insert(any(MesProTaskIssueDO.class));
    }

    @Test
    public void testUpdateTaskIssue_itemInvalid() {
        // 准备参数：物料保持原值
        MesProTaskIssueSaveReqVO reqVO = new MesProTaskIssueSaveReqVO()
                .setId(10L).setTaskId(1L).setSourceDocId(3L).setItemId(2L);
        // mock 方法（物料未通过存在且启用的校验）
        when(taskIssueMapper.selectById(10L)).thenReturn(new MesProTaskIssueDO().setItemId(2L));
        when(itemService.validateItemExistsAndEnable(2L)).thenThrow(exception(MD_ITEM_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> taskIssueService.updateTaskIssue(reqVO), MD_ITEM_NOT_EXISTS);
        // 断言：未更新
        verify(taskIssueMapper, never()).updateById(any(MesProTaskIssueDO.class));
    }

}
