package cn.iocoder.yudao.module.pms.job.kb;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.pms.service.kb.recycle.PmsKnowledgeRecycleService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PmsKnowledgeRecycleCleanJob} 的单元测试类
 *
 * @author 芋道源码
 */
public class PmsKnowledgeRecycleCleanJobTest extends BaseMockitoUnitTest {

    @InjectMocks
    private PmsKnowledgeRecycleCleanJob job;

    @Mock
    private PmsKnowledgeRecycleService recycleService;

    @Test
    public void testExecute() {
        // mock 方法（清理 2 条到期记录）
        when(recycleService.deleteExpiredRecycleRecordList(any(LocalDateTime.class))).thenReturn(2);

        // 调用
        LocalDateTime beginTime = LocalDateTime.now();
        String result = job.execute(null);
        LocalDateTime endTime = LocalDateTime.now();
        // 断言：返回执行结果，记录到任务日志
        assertEquals("清理知识库到期回收站记录 2 条", result);
        // 断言：截止时间是执行时刻往前推 30 天
        ArgumentCaptor<LocalDateTime> deleteTimeCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(recycleService).deleteExpiredRecycleRecordList(deleteTimeCaptor.capture());
        LocalDateTime deleteTime = deleteTimeCaptor.getValue();
        assertFalse(deleteTime.isBefore(beginTime.minusDays(30)));
        assertFalse(deleteTime.isAfter(endTime.minusDays(30)));
    }

}
