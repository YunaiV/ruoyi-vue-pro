package cn.iocoder.yudao.module.ai.controller.admin.model;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderImportModelsReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSimpleRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.service.model.AiModelProviderService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

// TODO @AI：这个类，可以删除掉；controller 一般不写单测噢；
/**
 * {@link AiModelProviderController} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiModelProviderControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiModelProviderController modelProviderController;

    @Mock
    private AiModelProviderService modelProviderService;

    @Test
    public void testGetModelProviderSimpleList_noSecret() {
        // mock 数据：包含禁用的供应商
        when(modelProviderService.getModelProviderList()).thenReturn(List.of(
                new AiModelProviderDO().setId(1L).setName("DeepSeek").setPlatform("DeepSeek")
                        .setStatus(CommonStatusEnum.ENABLE.getStatus()).setAvatar("https://www.iocoder.cn/1.png")
                        .setApiKey("sk-secret-123456").setUrl("https://internal.example.com/v1")
                        .setHeaders(Map.of("X-Token", "header-secret")).setRemark("生产环境"),
                new AiModelProviderDO().setId(2L).setName("智谱").setPlatform("ZhiPu")
                        .setStatus(CommonStatusEnum.DISABLE.getStatus()).setApiKey("sk-secret-654321")));

        // 调用
        CommonResult<List<AiModelProviderSimpleRespVO>> result = modelProviderController.getModelProviderSimpleList();
        // 断言：只返回展示字段，禁用的供应商也返回
        List<AiModelProviderSimpleRespVO> list = result.getData();
        assertEquals(2, list.size());
        assertEquals("DeepSeek", list.get(0).getPlatform());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), list.get(0).getStatus());
        assertEquals("https://www.iocoder.cn/1.png", list.get(0).getAvatar());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), list.get(1).getStatus());
        // 断言：序列化结果不含密钥、地址、请求头、备注
        String json = JsonUtils.toJsonString(list);
        for (String secret : List.of("apiKey", "url", "headers", "remark", "sk-secret", "internal.example.com",
                "header-secret", "生产环境")) {
            assertFalse(json.contains(secret), secret);
        }
    }

    @Test
    public void testImportRemoteModelList_mapping() throws NoSuchMethodException {
        // 断言：新地址与旧地址映射到同一个方法，权限共用
        PostMapping mapping = AiModelProviderController.class
                .getMethod("importRemoteModelList", AiModelProviderImportModelsReqVO.class).getAnnotation(PostMapping.class);
        assertArrayEquals(new String[]{"/import-model-list", "/import-models"}, mapping.value());
    }

}
