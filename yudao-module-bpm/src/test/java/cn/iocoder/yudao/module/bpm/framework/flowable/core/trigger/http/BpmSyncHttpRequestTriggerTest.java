package cn.iocoder.yudao.module.bpm.framework.flowable.core.trigger.http;

import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.simple.BpmSimpleModelNodeVO;
import cn.iocoder.yudao.module.bpm.enums.definition.BpmTriggerTypeEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmHttpRequestUtils;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceQueryService;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link BpmSyncHttpRequestTrigger} 的单元测试类
 *
 * @author 芋道源码
 */
public class BpmSyncHttpRequestTriggerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmSyncHttpRequestTrigger syncHttpRequestTrigger;

    @Mock
    private BpmProcessInstanceQueryService processInstanceQueryService;

    @Test
    public void testGetType() {
        assertEquals(BpmTriggerTypeEnum.HTTP_REQUEST, syncHttpRequestTrigger.getType());
    }

    @Test
    public void testExecute() {
        // mock 方法
        ProcessInstance processInstance = mock(ProcessInstance.class);
        when(processInstanceQueryService.getProcessInstance("process-instance-1")).thenReturn(processInstance);
        // 准备参数：配置了返回值到流程变量的映射
        List<KeyValue<String, String>> response = Collections.singletonList(new KeyValue<>("day", "data.day"));
        BpmSimpleModelNodeVO.TriggerSetting.HttpRequestTriggerSetting setting =
                new BpmSimpleModelNodeVO.TriggerSetting.HttpRequestTriggerSetting();
        setting.setUrl("http://127.0.0.1/sync");
        setting.setResponse(response);

        try (MockedStatic<BpmHttpRequestUtils> httpRequestUtilsMockedStatic = mockStatic(BpmHttpRequestUtils.class)) {
            // 调用
            syncHttpRequestTrigger.execute("process-instance-1", JsonUtils.toJsonString(setting));

            // 断言：同步请求需要处理返回值，并带上返回值的映射
            httpRequestUtilsMockedStatic.verify(() -> BpmHttpRequestUtils.executeBpmHttpRequest(same(processInstance),
                    eq("http://127.0.0.1/sync"), isNull(), isNull(), eq(true), eq(response)));
        }
    }

    @Test
    public void testExecute_settingEmpty() {
        try (MockedStatic<BpmHttpRequestUtils> httpRequestUtilsMockedStatic = mockStatic(BpmHttpRequestUtils.class)) {
            // 调用：没有请求配置
            syncHttpRequestTrigger.execute("process-instance-1", "");

            // 断言：不查询流程实例，不发起请求
            verifyNoInteractions(processInstanceQueryService);
            httpRequestUtilsMockedStatic.verifyNoInteractions();
        }
    }

}
