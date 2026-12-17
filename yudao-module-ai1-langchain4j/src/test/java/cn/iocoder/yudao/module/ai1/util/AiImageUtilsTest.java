package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageInputRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageOptions;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.model.image.ImageModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiImageUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiImageUtilsTest {

    @Test
    public void testBuildImageOptions_openAi() {
        // 准备参数
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("gpt-image-1")
                .setPrompt("一只猫").setWidth(1536).setHeight(1024)
                .setOptions(new AiImageDO.Options().setQuality("high"));

        // 调用
        AiImageOptions options = AiImageUtils.buildImageOptions(image);
        // 断言
        assertEquals("gpt-image-1", options.getModel());
        assertEquals(1536, options.getWidth());
        assertEquals(1024, options.getHeight());
        assertEquals("high", options.getQuality());
        assertNull(options.getImage());
    }

    @Test
    public void testBuildImageOptions_siliconFlow() {
        // 准备参数：参考图取第 1 张，引导系数转为 float
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.SILICONFLOW.getPlatform())
                .setModel("Qwen/Qwen-Image").setPrompt("年度报告封面").setNegativePrompt("文字")
                .setWidth(1664).setHeight(928)
                .setInputImages(Arrays.asList(
                        new AiImageDO.InputImage(AiImageInputRoleEnum.REFERENCE.getRole(), "https://file/1.png"),
                        new AiImageDO.InputImage(AiImageInputRoleEnum.REFERENCE.getRole(), "https://file/2.png")))
                .setOptions(new AiImageDO.Options().setSeed(42L).setSteps(30).setCfgScale(7.5));

        // 调用
        AiImageOptions options = AiImageUtils.buildImageOptions(image);
        // 断言
        assertEquals("Qwen/Qwen-Image", options.getModel());
        assertEquals(1664, options.getWidth());
        assertEquals(928, options.getHeight());
        assertEquals("文字", options.getNegativePrompt());
        assertEquals(42L, options.getSeed());
        assertEquals(30, options.getSteps());
        assertEquals(7.5F, options.getCfgScale());
        assertEquals("https://file/1.png", options.getImage());
    }

    @Test
    public void testBuildImageOptions_tongYi() {
        // 准备参数：通义万相按宽 * 高提交尺寸
        AiImageDO image = new AiImageDO().setPlatform(AiPlatformEnum.ALIBABA.getPlatform())
                .setModel("wanx2.1-t2i-turbo").setPrompt("一只猫").setWidth(1280).setHeight(720);

        // 调用
        AiImageOptions options = AiImageUtils.buildImageOptions(image);
        // 断言：宽高原样传递，不互换、不补默认值
        assertEquals("wanx2.1-t2i-turbo", options.getModel());
        assertEquals(1280, options.getWidth());
        assertEquals(720, options.getHeight());
    }

    @Test
    public void testBuildImageOptions_optionsNull() {
        // 准备参数：没有可选参数、没有参考图
        AiImageDO image = new AiImageDO().setModel("gpt-image-1").setPrompt("中国长城").setWidth(1536).setHeight(1024);

        // 调用
        AiImageOptions options = AiImageUtils.buildImageOptions(image);
        // 断言：未传的参数为空，由平台取默认值
        assertEquals("gpt-image-1", options.getModel());
        assertEquals(1536, options.getWidth());
        assertEquals(1024, options.getHeight());
        assertNull(options.getQuality());
        assertNull(options.getSeed());
        assertNull(options.getSteps());
        assertNull(options.getCfgScale());
        assertNull(options.getImage());
    }

    @Test
    public void testGenerateImage_base64() {
        // 准备参数：同时有地址时，优先 Base64，不下载地址
        ImageModel imageModel = prompt -> Response.from(Image.builder().base64Data("aGVsbG8=")
                .url("http://127.0.0.1:1/not-download.png").build());

        // 调用
        byte[] content = AiImageUtils.generateImage(imageModel, "一只猫");
        // 断言
        assertEquals("hello", new String(content, StandardCharsets.UTF_8));
    }

    @Test
    public void testGenerateImage_empty() {
        // 调用，并断言：没有地址与 Base64，视为生成结果为空
        assertEquals("生成结果为空", assertThrows(IllegalStateException.class,
                () -> AiImageUtils.generateImage(prompt -> Response.from(Image.builder().build()), "一只猫")).getMessage());
    }

    @Test
    public void testGenerateImage_blankBase64() {
        // 调用，并断言：原生输出空白 Base64 且没有地址，视为生成结果为空
        assertEquals("生成结果为空", assertThrows(IllegalStateException.class,
                () -> AiImageUtils.generateImage(prompt -> Response.from(Image.builder().base64Data("  ").build()),
                        "一只猫")).getMessage());
    }

    @Test
    public void testGenerateImage_otherException() {
        // 准备参数：自有协议模型的异常已是可展示的说明
        ImageModel imageModel = prompt -> {
            throw new IllegalStateException("绘图任务失败（FAILED）：提示词不合规");
        };

        // 调用，并断言：原样抛出，不改写
        assertEquals("绘图任务失败（FAILED）：提示词不合规", assertThrows(IllegalStateException.class,
                () -> AiImageUtils.generateImage(imageModel, "一只猫")).getMessage());
    }

    @Test
    public void testGetDimensionsRatio() {
        assertEquals("2:3", AiImageUtils.getDimensionsRatio("PORTRAIT"));
        assertEquals("3:2", AiImageUtils.getDimensionsRatio("LANDSCAPE"));
        assertEquals("1:1", AiImageUtils.getDimensionsRatio("SQUARE"));
        assertEquals("1:1", AiImageUtils.getDimensionsRatio(null));
    }

}
