package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

// TODO @AI：mapper test 去掉噢；
/**
 * {@link AiWorkflowRunMapper} 的单元测试：检查点写入只在运行中时生效，清空不限状态
 *
 * @author HUIHUI
 */
public class AiWorkflowRunMapperTest {

    @BeforeAll
    public static void initTableInfo() {
        // LambdaUpdateWrapper 需要实体的表信息才能解析列名
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AiWorkflowRunDO.class);
    }

    @Test
    public void testUpdateCheckpointById_write() {
        LambdaUpdateWrapper<AiWorkflowRunDO> wrapper = captureUpdateCheckpoint("{\"id\":\"c1\"}");

        // 写入：按编号且仍为运行中（停止、超时、清理先到时不再留下检查点）
        assertTrue(wrapper.getSqlSegment().contains("status"), wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().containsValue(AiWorkflowRunStatusEnum.RUNNING.getStatus()));
    }

    @Test
    public void testUpdateCheckpointById_clear() {
        LambdaUpdateWrapper<AiWorkflowRunDO> wrapper = captureUpdateCheckpoint(null);

        // 清空：只按编号，不限状态
        assertFalse(wrapper.getSqlSegment().contains("status"), wrapper.getSqlSegment());
        assertTrue(wrapper.getSqlSet().contains("checkpoint"), wrapper.getSqlSet());
    }

    @SuppressWarnings("unchecked")
    private static LambdaUpdateWrapper<AiWorkflowRunDO> captureUpdateCheckpoint(String checkpoint) {
        AiWorkflowRunMapper mapper = mock(AiWorkflowRunMapper.class, CALLS_REAL_METHODS);
        ArgumentCaptor<Wrapper<AiWorkflowRunDO>> captor = ArgumentCaptor.forClass(Wrapper.class);
        doReturn(1).when(mapper).update(isNull(), any());

        mapper.updateCheckpointById(1L, checkpoint);

        verify(mapper).update(isNull(), captor.capture());
        return (LambdaUpdateWrapper<AiWorkflowRunDO>) captor.getValue();
    }

}
