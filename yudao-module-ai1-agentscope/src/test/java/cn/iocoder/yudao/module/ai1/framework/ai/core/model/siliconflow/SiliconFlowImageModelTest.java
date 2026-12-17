package cn.iocoder.yudao.module.ai1.framework.ai.core.model.siliconflow;

import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SiliconFlowImageModel} 的单元测试类
 *
 * @author 芋道源码
 */
public class SiliconFlowImageModelTest {

    @Test
    public void testBuildEndpoint_withoutVersion() {
        // 调用
        String endpoint = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn/").buildEndpoint();
        // 断言
        assertEquals("https://api.siliconflow.cn/v1/images/generations", endpoint);
    }

    @Test
    public void testBuildEndpoint_withVersion() {
        // 调用：按 OpenAI 兼容习惯填写的地址已带 /v1
        String endpoint = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn/v1/").buildEndpoint();
        // 断言：不重复拼接 /v1
        assertEquals("https://api.siliconflow.cn/v1/images/generations", endpoint);
    }

    @Test
    public void testBuildBody_optionalParamsOmitted() {
        // 准备参数：未传随机种子、步数、引导系数
        AiImageRequest request = new AiImageRequest().setModel("black-forest-labs/FLUX.1-schnell").setPrompt("一只猫");

        // 调用
        Map<String, Object> body = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn").buildBody(request);

        // 断言：未传的可选参数不发送，由平台按模型取默认值
        assertEquals("black-forest-labs/FLUX.1-schnell", body.get("model"));
        assertEquals("一只猫", body.get("prompt"));
        assertFalse(body.containsKey("seed"));
        assertFalse(body.containsKey("num_inference_steps"));
        assertFalse(body.containsKey("guidance_scale"));
    }

    @Test
    public void testBuildBody_optionalParamsExplicit() {
        // 准备参数：显式传递随机种子、步数、引导系数
        AiImageRequest request = new AiImageRequest().setModel("Kwai-Kolors/Kolors").setPrompt("一只猫")
                .setSeed(42L).setSteps(20).setCfgScale(7.5F);

        // 调用
        Map<String, Object> body = new SiliconFlowImageModel("sk-test", "https://api.siliconflow.cn").buildBody(request);

        // 断言：显式配置原样发送
        assertEquals(42L, body.get("seed"));
        assertEquals(20, body.get("num_inference_steps"));
        assertEquals(7.5F, body.get("guidance_scale"));
    }

}
