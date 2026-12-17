package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageInputRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageRequest;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiImageUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiImageUtilsTest {

    @Test
    public void testBuildImageRequest_openAi() {
        // 准备参数
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("gpt-image-1")
                .setPrompt("一只猫").setWidth(1536).setHeight(1024)
                .setOptions(new AiImageDO.Options().setQuality("high"));

        // 调用
        AiImageRequest request = AiImageUtils.buildImageRequest(image);
        // 断言
        assertEquals("gpt-image-1", request.getModel());
        assertEquals("一只猫", request.getPrompt());
        assertEquals(1536, request.getWidth());
        assertEquals(1024, request.getHeight());
        assertEquals("high", request.getQuality());
        assertNull(request.getImage());
    }

    @Test
    public void testBuildImageRequest_siliconFlow() {
        // 准备参数：参考图取第 1 张，引导系数转为 float
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.SILICONFLOW.getPlatform())
                .setModel("Qwen/Qwen-Image").setPrompt("年度报告封面").setNegativePrompt("文字")
                .setWidth(1664).setHeight(928)
                .setInputImages(Arrays.asList(
                        new AiImageDO.InputImage(AiImageInputRoleEnum.REFERENCE.getRole(), "https://file/1.png"),
                        new AiImageDO.InputImage(AiImageInputRoleEnum.REFERENCE.getRole(), "https://file/2.png")))
                .setOptions(new AiImageDO.Options().setSeed(42L).setSteps(30).setCfgScale(7.5));

        // 调用
        AiImageRequest request = AiImageUtils.buildImageRequest(image);
        // 断言
        assertEquals("Qwen/Qwen-Image", request.getModel());
        assertEquals("年度报告封面", request.getPrompt());
        assertEquals(1664, request.getWidth());
        assertEquals(928, request.getHeight());
        assertEquals("文字", request.getNegativePrompt());
        assertEquals(42L, request.getSeed());
        assertEquals(30, request.getSteps());
        assertEquals(7.5F, request.getCfgScale());
        assertEquals("https://file/1.png", request.getImage());
    }

    @Test
    public void testBuildImageRequest_tongYi() {
        // 准备参数：通义万相按宽 * 高提交尺寸
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.ALIBABA.getPlatform())
                .setModel("wanx2.1-t2i-turbo").setPrompt("一只猫").setWidth(1280).setHeight(720);

        // 调用
        AiImageRequest request = AiImageUtils.buildImageRequest(image);
        // 断言：宽高原样传递，不互换、不补默认值
        assertEquals("wanx2.1-t2i-turbo", request.getModel());
        assertEquals("一只猫", request.getPrompt());
        assertEquals(1280, request.getWidth());
        assertEquals(720, request.getHeight());
    }

    @Test
    public void testBuildImageRequest_optionsNull() {
        // 准备参数：没有可选参数、没有参考图
        AiImageDO image = new AiImageDO().setModel("gpt-image-1").setPrompt("中国长城").setWidth(1536).setHeight(1024);

        // 调用
        AiImageRequest request = AiImageUtils.buildImageRequest(image);
        // 断言：未传的参数为空，由平台取默认值
        assertEquals("gpt-image-1", request.getModel());
        assertEquals(1536, request.getWidth());
        assertEquals(1024, request.getHeight());
        assertNull(request.getQuality());
        assertNull(request.getSeed());
        assertNull(request.getSteps());
        assertNull(request.getCfgScale());
        assertNull(request.getImage());
    }

    @Test
    public void testGetDimensionsRatio() {
        assertEquals("2:3", AiImageUtils.getDimensionsRatio("PORTRAIT"));
        assertEquals("3:2", AiImageUtils.getDimensionsRatio("LANDSCAPE"));
        assertEquals("1:1", AiImageUtils.getDimensionsRatio("SQUARE"));
        assertEquals("1:1", AiImageUtils.getDimensionsRatio(null));
    }

}
