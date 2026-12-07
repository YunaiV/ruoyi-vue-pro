package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.AiImageDrawReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.midjourney.AiMidjourneyImagineReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.creation.image.AiImageService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import jakarta.validation.Validation;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowImageNodeHandler} 的单元测试：复用绘画的提交（通用 / Seedream 走 drawImage，MJ 走 midjourneyImagine）、
 * 参数渲染与参考图展开、按画图页 VO 校验、轮询结果（成功、失败、中断）、不重试
 *
 * @author 芋道源码
 */
public class AiWorkflowImageNodeHandlerTest {

    private AiWorkflowImageNodeHandler handler;
    private YudaoAiProperties aiProperties;
    private AiImageService imageService;
    private AiModelService modelService;

    @BeforeEach
    public void setUp() {
        imageService = mock(AiImageService.class);
        modelService = mock(AiModelService.class);
        handler = new AiWorkflowImageNodeHandler();
        aiProperties = new YudaoAiProperties();
        aiProperties.getWorkflow().getImage().setPollInterval(Duration.ofMillis(10));
        ReflectionTestUtils.setField(handler, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(handler, "imageService", imageService);
        ReflectionTestUtils.setField(handler, "modelService", modelService);
        ReflectionTestUtils.setField(handler, "validator", Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator()).buildValidatorFactory().getValidator());
    }

    @Test
    public void testExecute_draw() {
        mockModel(1L, "DouBao");
        when(imageService.drawImage(eq(7L), any(AiImageDrawReqVO.class))).thenReturn(100L);
        // 第一次查询仍在进行中，第二次成功
        when(imageService.getImage(100L)).thenReturn(image(100L, AiImageStatusEnum.IN_PROGRESS, null),
                image(100L, AiImageStatusEnum.SUCCESS, "https://img/1.png"));

        AiWorkflowNodeContext context = context(7L, "{\"modelId\":1,\"prompt\":\"画 {{start.q}}\",\"negativePrompt\":\"\","
                + "\"referenceImageUrls\":[\"{{start.urls}}\",\"https://c.png\"],\"sizeLevel\":\"2K\",\"width\":1024,"
                + "\"height\":768,\"timeoutSeconds\":60}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // 输入快照：渲染后的请求参数，参考图数组展开，不含超时
        assertEquals("画 猫", inputs.get("prompt"));
        assertEquals(Arrays.asList("https://a.png", "https://b.png", "https://c.png"), inputs.get("referenceImageUrls"));
        assertFalse(inputs.containsKey("negativePrompt"));
        assertFalse(inputs.containsKey("timeoutSeconds"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        ArgumentCaptor<AiImageDrawReqVO> captor = ArgumentCaptor.forClass(AiImageDrawReqVO.class);
        verify(imageService).drawImage(eq(7L), captor.capture());
        assertEquals(1L, captor.getValue().getModelId());
        assertEquals("2K", captor.getValue().getSizeLevel());
        assertEquals(1024, captor.getValue().getWidth());
        assertEquals(3, captor.getValue().getReferenceImageUrls().size());
        verify(imageService, never()).midjourneyImagine(anyLong(), any());
        assertEquals(100L, outputs.get("imageId"));
        assertEquals("https://img/1.png", outputs.get("url"));
        assertEquals(Collections.singletonList("https://img/1.png"), outputs.get("urls"));
        assertEquals(1024, outputs.get("width"));
    }

    @Test
    public void testExecute_midjourney() {
        mockModel(2L, AiPlatformEnum.MIDJOURNEY.getPlatform());
        when(imageService.midjourneyImagine(eq(0L), any(AiMidjourneyImagineReqVO.class))).thenReturn(200L);
        when(imageService.getImage(200L)).thenReturn(image(200L, AiImageStatusEnum.SUCCESS, "https://img/mj.png"));

        // 没有触发用户时记为 0；未配置生成方式时为文生图
        AiWorkflowNodeContext context = context(null, "{\"modelId\":2,\"prompt\":\"cat\",\"version\":\"--v 7\",\"aspectRatio\":\"1:1\"}");
        Map<String, Object> outputs = handler.execute(context, handler.buildInputs(context)).getOutputs();

        ArgumentCaptor<AiMidjourneyImagineReqVO> captor = ArgumentCaptor.forClass(AiMidjourneyImagineReqVO.class);
        verify(imageService).midjourneyImagine(eq(0L), captor.capture());
        assertEquals(20, captor.getValue().getMode());
        assertEquals("--v 7", captor.getValue().getVersion());
        verify(imageService, never()).drawImage(anyLong(), any());
        assertEquals("https://img/mj.png", outputs.get("url"));
    }

    @Test
    public void testExecute_invalid() {
        // 模型不是图片模型
        AiModelDO chatModel = new AiModelDO();
        chatModel.setId(3L);
        chatModel.setName("chat");
        chatModel.setType(AiModelTypeEnum.CHAT.getType());
        chatModel.setPlatform("OpenAI");
        when(modelService.validateModel(3L)).thenReturn(chatModel);
        AiWorkflowNodeContext context = context(1L, "{\"modelId\":3,\"prompt\":\"p\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertTrue(ex.getMessage().contains("不是图片模型"), ex.getMessage());

        // MJ 缺少版本、比例：按画图页 VO 校验，不提交
        mockModel(2L, AiPlatformEnum.MIDJOURNEY.getPlatform());
        AiWorkflowNodeContext mjContext = context(1L, "{\"modelId\":2,\"prompt\":\"p\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(mjContext, handler.buildInputs(mjContext)));
        assertTrue(ex.getMessage().contains("生图参数不正确"), ex.getMessage());
        verify(imageService, never()).midjourneyImagine(anyLong(), any());
    }

    @Test
    public void testExecute_fail() {
        mockModel(1L, "OpenAI");
        when(imageService.drawImage(anyLong(), any(AiImageDrawReqVO.class))).thenReturn(100L);
        AiImageDO failed = image(100L, AiImageStatusEnum.FAIL, null);
        failed.setErrorMessage("内容不合规");
        when(imageService.getImage(100L)).thenReturn(failed);

        AiWorkflowNodeContext context = context(1L, "{\"modelId\":1,\"prompt\":\"p\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("生图失败：内容不合规", ex.getMessage());
    }

    @Test
    public void testExecute_interrupted() throws Exception {
        mockModel(1L, "OpenAI");
        when(imageService.drawImage(anyLong(), any(AiImageDrawReqVO.class))).thenReturn(100L);
        when(imageService.getImage(100L)).thenReturn(image(100L, AiImageStatusEnum.IN_PROGRESS, null));
        aiProperties.getWorkflow().getImage().setPollInterval(Duration.ofMillis(50));

        // 等待中被中断（超时、停止）：节点失败，不再查询
        AiWorkflowNodeContext context = context(1L, "{\"modelId\":1,\"prompt\":\"p\"}");
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Thread thread = new Thread(() -> {
            try {
                handler.execute(context, handler.buildInputs(context));
            } catch (Throwable ex) {
                error.set(ex);
            } finally {
                done.countDown();
            }
        });
        thread.start();
        Thread.sleep(200);
        thread.interrupt();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertTrue(error.get() instanceof IllegalStateException, String.valueOf(error.get()));
        assertTrue(error.get().getMessage().contains("可能稍后完成"));
    }

    @Test
    public void testTimeoutAndRetries() {
        assertEquals(300, handler.getTimeoutSeconds(context(1L, "{}").getNode()));
        assertEquals(600, handler.getTimeoutSeconds(context(1L, "{\"timeoutSeconds\":1000}").getNode()));
        // 每次提交都会计费：不重试
        assertEquals(0, handler.getMaxRetries(context(1L, "{\"maxRetries\":2}").getNode()));
    }

    private void mockModel(Long id, String platform) {
        AiModelDO model = new AiModelDO();
        model.setId(id);
        model.setName("image-" + id);
        model.setType(AiModelTypeEnum.IMAGE.getType());
        model.setPlatform(platform);
        when(modelService.validateModel(id)).thenReturn(model);
    }

    private static AiImageDO image(Long id, AiImageStatusEnum status, String picUrl) {
        AiImageDO image = new AiImageDO();
        image.setId(id);
        image.setStatus(status.getStatus());
        image.setPicUrl(picUrl);
        image.setWidth(1024);
        image.setHeight(768);
        return image;
    }

    private static AiWorkflowNodeContext context(Long userId, String config) {
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("q", "猫");
        start.put("urls", Arrays.asList("https://a.png", " https://b.png "));
        Map<String, Object> state = new HashMap<>();
        state.put("start", start);
        return new AiWorkflowNodeContext(1L, 1L, userId,
                new AiWorkflowRunGraph.Node("image_1", "image", "生图", JSONObject.parseObject(config)), state);
    }

}
