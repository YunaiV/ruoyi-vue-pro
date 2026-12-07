package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.asr.vo.AiAsrRecognizeReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo.AiMindMapGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo.AiMindMapGenerateRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.music.vo.AiMusicGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.ocr.vo.AiOcrRecognizeReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.speech.vo.AiSpeechGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.video.vo.AiVideoGenerateReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.asr.AiAsrDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.music.AiMusicDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.ocr.AiOcrDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.speech.AiSpeechDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.video.AiVideoDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.creation.asr.AiAsrStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.music.AiMusicStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.ocr.AiOcrStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.speech.AiSpeechStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.video.AiVideoStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.creation.asr.AiAsrService;
import cn.iocoder.yudao.module.ai1.service.creation.mindmap.AiMindMapService;
import cn.iocoder.yudao.module.ai1.service.creation.music.AiMusicService;
import cn.iocoder.yudao.module.ai1.service.creation.ocr.AiOcrService;
import cn.iocoder.yudao.module.ai1.service.creation.speech.AiSpeechService;
import cn.iocoder.yudao.module.ai1.service.creation.video.AiVideoService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import com.alibaba.fastjson2.JSONObject;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 创作类节点（文字识别、语音识别、语音合成、生成视频、生成音乐、思维导图）处理器的单元测试：
 * 复用创作服务的请求 VO 与链路、引用渲染、地址协议、等待终态（成功、失败、中断）、多首音乐的汇总、超时上限与不重试
 *
 * @author 芋道源码
 */
public class AiWorkflowCreationNodeHandlerTest {

    private YudaoAiProperties aiProperties;
    private Validator validator;

    @BeforeEach
    public void setUp() {
        aiProperties = new YudaoAiProperties();
        aiProperties.getWorkflow().getSpeech().setPollInterval(Duration.ofMillis(10));
        aiProperties.getWorkflow().getVideo().setPollInterval(Duration.ofMillis(10));
        aiProperties.getWorkflow().getMusic().setPollInterval(Duration.ofMillis(10));
        validator = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator()).buildValidatorFactory().getValidator();
    }

    // ========== 文字识别、语音识别 ==========

    @Test
    public void testOcr_success() {
        AiOcrService ocrService = mock(AiOcrService.class);
        AiModelService modelService = mock(AiModelService.class);
        AiWorkflowOcrNodeHandler handler = new AiWorkflowOcrNodeHandler();
        inject(handler, "ocrService", ocrService);
        inject(handler, "modelService", modelService);
        when(modelService.validateModel(1L)).thenReturn(model(1L, AiModelTypeEnum.OCR));
        AiOcrDO ocr = new AiOcrDO();
        ocr.setId(10L);
        ocr.setStatus(AiOcrStatusEnum.SUCCESS.getStatus());
        ocr.setOriginalText("发票号码 123");
        when(ocrService.recognizeOcr(eq(7L), any(AiOcrRecognizeReqVO.class))).thenReturn(ocr);

        // 地址可以引用上游节点，渲染后去掉首尾空白
        AiWorkflowNodeContext context = context(7L, "ocr", "{\"modelId\":1,\"fileUrl\":\"{{start.image}}\"}");
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals("https://a.png", inputs.get("fileUrl"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        ArgumentCaptor<AiOcrRecognizeReqVO> captor = ArgumentCaptor.forClass(AiOcrRecognizeReqVO.class);
        verify(ocrService).recognizeOcr(eq(7L), captor.capture());
        assertEquals("https://a.png", captor.getValue().getFileUrl());
        assertEquals(10L, outputs.get("ocrId"));
        assertEquals("发票号码 123", outputs.get("text"));
    }

    @Test
    public void testOcr_invalid() {
        AiOcrService ocrService = mock(AiOcrService.class);
        AiModelService modelService = mock(AiModelService.class);
        AiWorkflowOcrNodeHandler handler = new AiWorkflowOcrNodeHandler();
        inject(handler, "ocrService", ocrService);
        inject(handler, "modelService", modelService);

        // 引用取到的不是 http(s) 地址：不识别
        AiWorkflowNodeContext fileContext = context(1L, "ocr", "{\"modelId\":1,\"fileUrl\":\"file:///etc/{{start.q}}\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(fileContext, handler.buildInputs(fileContext)));
        assertEquals("文字识别失败：图片地址必须以 http:// 或 https:// 开头", ex.getMessage());
        // 模型不是文字识别模型：不下载、不识别
        when(modelService.validateModel(2L)).thenReturn(model(2L, AiModelTypeEnum.CHAT));
        AiWorkflowNodeContext modelContext = context(1L, "ocr", "{\"modelId\":2,\"fileUrl\":\"https://a.png\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(modelContext, handler.buildInputs(modelContext)));
        assertTrue(ex.getMessage().contains("不是文字识别模型"), ex.getMessage());
        verify(ocrService, never()).recognizeOcr(anyLong(), any());
    }

    @Test
    public void testAsr_fail() {
        AiAsrService asrService = mock(AiAsrService.class);
        AiWorkflowAsrNodeHandler handler = new AiWorkflowAsrNodeHandler();
        inject(handler, "asrService", asrService);
        AiAsrDO asr = new AiAsrDO();
        asr.setId(20L);
        asr.setStatus(AiAsrStatusEnum.FAIL.getStatus());
        asr.setErrorMessage("音频不正确：采样率不支持");
        when(asrService.recognizeAsr(eq(0L), any(AiAsrRecognizeReqVO.class))).thenReturn(asr);

        // 没有触发用户时记为 0；识别失败时节点失败，原因带上识别记录编号
        AiWorkflowNodeContext context = context(null, "asr", "{\"modelId\":3,\"fileUrl\":\"https://a.wav\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("语音识别失败：音频不正确：采样率不支持（识别记录 20）", ex.getMessage());
    }

    // ========== 语音合成 ==========

    @Test
    public void testSpeech_success() {
        AiSpeechService speechService = mock(AiSpeechService.class);
        AiWorkflowSpeechNodeHandler handler = new AiWorkflowSpeechNodeHandler();
        inject(handler, "speechService", speechService);
        when(speechService.generateSpeech(eq(7L), any(AiSpeechGenerateReqVO.class))).thenReturn(30L);
        // 第一次查询仍在生成中，第二次已完成；每次都通过 getSpeechMy（生成中的会同步一次）
        when(speechService.getSpeechMy(30L, 7L)).thenReturn(speech(30L, AiSpeechStatusEnum.IN_PROGRESS),
                speech(30L, AiSpeechStatusEnum.SUCCESS));

        AiWorkflowNodeContext context = context(7L, "speech",
                "{\"modelId\":4,\"inputText\":\"你好，{{start.q}}\",\"voice\":\" Cherry \",\"format\":\"wav\",\"speed\":1.2,\"timeoutSeconds\":60}");
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals("你好，猫", inputs.get("inputText"));
        assertFalse(inputs.containsKey("timeoutSeconds"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        ArgumentCaptor<AiSpeechGenerateReqVO> captor = ArgumentCaptor.forClass(AiSpeechGenerateReqVO.class);
        verify(speechService).generateSpeech(eq(7L), captor.capture());
        assertEquals("Cherry", captor.getValue().getVoice());
        assertEquals(1.2, captor.getValue().getSpeed());
        verify(speechService, times(2)).getSpeechMy(30L, 7L);
        assertEquals(30L, outputs.get("speechId"));
        assertEquals("https://f/speech-30.wav", outputs.get("url"));
        assertEquals("wav", outputs.get("format"));
    }

    @Test
    public void testSpeech_invalidAndFail() {
        AiSpeechService speechService = mock(AiSpeechService.class);
        AiWorkflowSpeechNodeHandler handler = new AiWorkflowSpeechNodeHandler();
        inject(handler, "speechService", speechService);

        // 朗读文本渲染后为空：按语音页 VO 校验，不提交
        AiWorkflowNodeContext emptyContext = context(1L, "speech", "{\"modelId\":4,\"inputText\":\"{{start.none}}\",\"voice\":\"v\",\"format\":\"mp3\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(emptyContext, handler.buildInputs(emptyContext)));
        assertTrue(ex.getMessage().contains("朗读文本不能为空"), ex.getMessage());
        verify(speechService, never()).generateSpeech(anyLong(), any());

        // 合成失败
        when(speechService.generateSpeech(eq(1L), any(AiSpeechGenerateReqVO.class))).thenReturn(31L);
        AiSpeechDO failed = speech(31L, AiSpeechStatusEnum.FAIL);
        failed.setErrorMessage("生成超时：超过 10 分钟未完成");
        when(speechService.getSpeechMy(31L, 1L)).thenReturn(failed);
        AiWorkflowNodeContext context = context(1L, "speech", "{\"modelId\":4,\"inputText\":\"hi\",\"voice\":\"v\",\"format\":\"mp3\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("语音合成失败：生成超时：超过 10 分钟未完成（语音记录 31）", ex.getMessage());
        // 先查询再等待：第一次就已失败，只查询一次
        verify(speechService, times(1)).getSpeechMy(31L, 1L);

        // 同步后读回为空（并发删除）：明确失败，带上语音记录编号
        when(speechService.generateSpeech(eq(1L), any(AiSpeechGenerateReqVO.class))).thenReturn(32L);
        when(speechService.getSpeechMy(32L, 1L)).thenReturn(null);
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("语音合成失败：语音记录(32)已不存在", ex.getMessage());
    }

    // ========== 生成视频 ==========

    @Test
    public void testVideo_success() {
        AiVideoService videoService = mock(AiVideoService.class);
        AiWorkflowVideoNodeHandler handler = new AiWorkflowVideoNodeHandler();
        inject(handler, "videoService", videoService);
        when(videoService.generateVideo(eq(7L), any(AiVideoGenerateReqVO.class))).thenReturn(40L);
        when(videoService.getVideo(40L)).thenReturn(video(40L, AiVideoStatusEnum.IN_PROGRESS),
                video(40L, AiVideoStatusEnum.SAVING), video(40L, AiVideoStatusEnum.SUCCESS));

        // 输入文件按角色渲染：引用取到数组时展开，空项、没有地址的角色去掉；未配置创作类型时为视频生成
        AiWorkflowNodeContext context = context(7L, "video", "{\"modelId\":5,\"mode\":\"reference\",\"prompt\":\"{{start.q}} 奔跑\","
                + "\"duration\":5,\"ratio\":\"16:9\",\"options\":{\"seed\":42,\"watermark\":false},"
                + "\"inputUrls\":{\"reference_image\":[\"{{start.urls}}\",\"\"],\"reference_video\":[]},\"timeoutSeconds\":600}");
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals(1, inputs.get("type"));
        assertEquals("猫 奔跑", inputs.get("prompt"));
        assertEquals(Collections.singletonMap("reference_image", Arrays.asList("https://a.png", "https://b.png")), inputs.get("inputUrls"));
        assertFalse(inputs.containsKey("timeoutSeconds"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        ArgumentCaptor<AiVideoGenerateReqVO> captor = ArgumentCaptor.forClass(AiVideoGenerateReqVO.class);
        verify(videoService).generateVideo(eq(7L), captor.capture());
        assertEquals("reference", captor.getValue().getMode());
        assertEquals(5, captor.getValue().getDuration());
        assertEquals(42L, captor.getValue().getOptions().getSeed());
        assertEquals(2, captor.getValue().getInputUrls().get("reference_image").size());
        verify(videoService, times(3)).getVideo(40L);
        assertEquals(40L, outputs.get("videoId"));
        assertEquals("https://f/video-40.mp4", outputs.get("url"));
        assertEquals(5, outputs.get("duration"));
    }

    @Test
    public void testVideo_submitFailAndInvalidUrl() {
        AiVideoService videoService = mock(AiVideoService.class);
        AiWorkflowVideoNodeHandler handler = new AiWorkflowVideoNodeHandler();
        inject(handler, "videoService", videoService);
        // 提交结果未知：视频服务已置为已失败，节点立即失败，不重新提交
        when(videoService.generateVideo(eq(1L), any(AiVideoGenerateReqVO.class))).thenReturn(41L);
        AiVideoDO failed = video(41L, AiVideoStatusEnum.FAIL);
        failed.setErrorMessage("提交结果未知，请勿重复提交");
        when(videoService.getVideo(41L)).thenReturn(failed);
        AiWorkflowNodeContext context = context(1L, "video", "{\"modelId\":5,\"prompt\":\"p\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("视频生成失败：提交结果未知，请勿重复提交（视频记录 41）", ex.getMessage());
        verify(videoService, times(1)).generateVideo(anyLong(), any());

        // 输入文件不是 http(s)：不提交
        AiWorkflowNodeContext urlContext = context(1L, "video",
                "{\"modelId\":5,\"mode\":\"image\",\"prompt\":\"p\",\"inputUrls\":{\"first_frame\":[\"ftp://a.png\"]}}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(urlContext, handler.buildInputs(urlContext)));
        assertEquals("视频生成失败：输入文件地址必须以 http:// 或 https:// 开头", ex.getMessage());
        // http(s) 但没有主机、格式不正确：不提交（只校验格式与主机非空，不限制主机）
        AiWorkflowNodeContext noHostContext = context(1L, "video",
                "{\"modelId\":5,\"mode\":\"image\",\"prompt\":\"p\",\"inputUrls\":{\"first_frame\":[\"https:///a.png\"]}}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(noHostContext, handler.buildInputs(noHostContext)));
        assertEquals("视频生成失败：输入文件地址缺少主机", ex.getMessage());
        AiWorkflowNodeContext badContext = context(1L, "video",
                "{\"modelId\":5,\"mode\":\"image\",\"prompt\":\"p\",\"inputUrls\":{\"first_frame\":[\"https://a b.png\"]}}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(badContext, handler.buildInputs(badContext)));
        assertEquals("视频生成失败：输入文件地址格式不正确", ex.getMessage());
        verify(videoService, times(1)).generateVideo(anyLong(), any());
    }

    @Test
    public void testVideo_interrupted() throws Exception {
        AiVideoService videoService = mock(AiVideoService.class);
        AiWorkflowVideoNodeHandler handler = new AiWorkflowVideoNodeHandler();
        inject(handler, "videoService", videoService);
        when(videoService.generateVideo(anyLong(), any(AiVideoGenerateReqVO.class))).thenReturn(42L);
        when(videoService.getVideo(42L)).thenReturn(video(42L, AiVideoStatusEnum.IN_PROGRESS));
        aiProperties.getWorkflow().getVideo().setPollInterval(Duration.ofMillis(50));

        // 等待中被中断（超时、停止）：节点失败，说明带上视频记录编号；视频记录由同步任务继续收尾
        Throwable error = runAndInterrupt(handler, context(1L, "video", "{\"modelId\":5,\"prompt\":\"p\"}"));
        assertTrue(error instanceof IllegalStateException, String.valueOf(error));
        assertTrue(error.getMessage().contains("视频记录(42)可能稍后完成"), error.getMessage());
    }

    // ========== 生成音乐 ==========

    @Test
    public void testMusic_success() {
        AiMusicService musicService = mock(AiMusicService.class);
        AiWorkflowMusicNodeHandler handler = new AiWorkflowMusicNodeHandler();
        inject(handler, "musicService", musicService);
        when(musicService.generateMusic(eq(7L), any(AiMusicGenerateReqVO.class))).thenReturn(50L);
        // 占位行：生成中 → 拆分为两首（第 1 首沿用占位行）
        when(musicService.getMusic(50L)).thenReturn(music(50L, AiMusicStatusEnum.IN_PROGRESS, null),
                music(50L, AiMusicStatusEnum.SAVING, "c1"), music(50L, AiMusicStatusEnum.SUCCESS, "c1"));
        // 拆分后：第一次查询第 2 首仍在转存，第二次两首都结束，其中第 2 首失败
        AiMusicDO second = music(51L, AiMusicStatusEnum.FAIL, "c2");
        when(musicService.getMusicListByTask(9L, "t1")).thenReturn(
                Arrays.asList(music(50L, AiMusicStatusEnum.SAVING, "c1"), music(51L, AiMusicStatusEnum.SAVING, "c2")),
                Arrays.asList(music(50L, AiMusicStatusEnum.SUCCESS, "c1"), second));

        AiWorkflowNodeContext context = context(7L, "music", "{\"modelId\":6,\"generateMode\":2,\"title\":\"{{start.q}}之歌\","
                + "\"lyric\":\"[Verse]\\n{{start.q}}\",\"tags\":\"pop\",\"makeInstrumental\":false}");
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals("猫之歌", inputs.get("title"));
        assertFalse(inputs.containsKey("prompt"));
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();

        ArgumentCaptor<AiMusicGenerateReqVO> captor = ArgumentCaptor.forClass(AiMusicGenerateReqVO.class);
        verify(musicService).generateMusic(eq(7L), captor.capture());
        assertEquals(2, captor.getValue().getGenerateMode());
        assertEquals("[Verse]\n猫", captor.getValue().getLyric());
        // 只输出已完成的各首
        assertEquals(50L, outputs.get("musicId"));
        assertEquals(Collections.singletonList(50L), outputs.get("musicIds"));
        assertEquals("https://f/music-50.mp3", outputs.get("url"));
        assertEquals(Collections.singletonList("https://f/music-50.mp3"), outputs.get("urls"));
        assertEquals("title-50", outputs.get("title"));
        assertEquals(120.5, outputs.get("duration"));
    }

    @Test
    public void testMusic_fail() {
        AiMusicService musicService = mock(AiMusicService.class);
        AiWorkflowMusicNodeHandler handler = new AiWorkflowMusicNodeHandler();
        inject(handler, "musicService", musicService);

        // 灵感模式缺少描述：按音乐页 VO 校验，不提交
        AiWorkflowNodeContext invalidContext = context(1L, "music", "{\"modelId\":6,\"generateMode\":1}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(invalidContext, handler.buildInputs(invalidContext)));
        assertTrue(ex.getMessage().contains("请输入歌曲描述"), ex.getMessage());
        verify(musicService, never()).generateMusic(anyLong(), any());

        // 未拆分就已失败（提交中转失败）：节点立即失败
        when(musicService.generateMusic(eq(1L), any(AiMusicGenerateReqVO.class))).thenReturn(52L);
        AiMusicDO failed = music(52L, AiMusicStatusEnum.FAIL, null);
        failed.setErrorMessage("中转服务请求失败，请稍后重试");
        when(musicService.getMusic(52L)).thenReturn(failed);
        AiWorkflowNodeContext context = context(1L, "music", "{\"modelId\":6,\"generateMode\":1,\"prompt\":\"毕业\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("音乐生成失败：中转服务请求失败，请稍后重试（音乐记录 52）", ex.getMessage());

        // 拆分后各首都失败：节点失败
        when(musicService.generateMusic(eq(1L), any(AiMusicGenerateReqVO.class))).thenReturn(53L);
        when(musicService.getMusic(53L)).thenReturn(music(53L, AiMusicStatusEnum.FAIL, "c1"));
        AiMusicDO clipFailed = music(53L, AiMusicStatusEnum.FAIL, "c1");
        clipFailed.setErrorMessage("中转未返回音频");
        when(musicService.getMusicListByTask(9L, "t1")).thenReturn(Collections.singletonList(clipFailed));
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("音乐生成失败：中转未返回音频（音乐记录 53）", ex.getMessage());

        // 已完成但没有音频地址：不输出编号与地址不对应的结果，明确失败
        when(musicService.generateMusic(eq(1L), any(AiMusicGenerateReqVO.class))).thenReturn(54L);
        when(musicService.getMusic(54L)).thenReturn(music(54L, AiMusicStatusEnum.SUCCESS, "c1"));
        AiMusicDO noAudio = music(54L, AiMusicStatusEnum.SUCCESS, "c1");
        noAudio.setAudioUrl(null);
        when(musicService.getMusicListByTask(9L, "t1")).thenReturn(Collections.singletonList(noAudio));
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("音乐生成失败：已完成但没有音频地址（音乐记录 54）", ex.getMessage());

        // 已拆分却查不到同一任务的歌曲（已被删除）：明确失败，不当作未结束一直等待
        when(musicService.getMusicListByTask(9L, "t1")).thenReturn(Collections.<AiMusicDO>emptyList());
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("音乐生成失败：没有查到拆分出的歌曲（音乐记录 54）", ex.getMessage());

        // 未拆分却不是待处理、生成中、已失败（不是正常过渡）：明确失败
        when(musicService.generateMusic(eq(1L), any(AiMusicGenerateReqVO.class))).thenReturn(55L);
        when(musicService.getMusic(55L)).thenReturn(music(55L, AiMusicStatusEnum.SUCCESS, null));
        ex = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals("音乐生成失败：已结束但没有拆分出歌曲（音乐记录 55）", ex.getMessage());
    }

    // ========== 思维导图 ==========

    @Test
    public void testMindMap() {
        AiMindMapService mindMapService = mock(AiMindMapService.class);
        AiWorkflowMindMapNodeHandler handler = new AiWorkflowMindMapNodeHandler();
        inject(handler, "mindMapService", mindMapService);
        when(mindMapService.generateMindMap(any(AiMindMapGenerateReqVO.class), eq(7L))).thenReturn(Flux.just(
                CommonResult.success(new AiMindMapGenerateRespVO().setId(60L).setContent("# 猫\n")),
                CommonResult.success(new AiMindMapGenerateRespVO().setId(60L).setContent("## 习性")
                        .setInputTokens(10L).setOutputTokens(5L).setTotalTokens(15L)),
                // 终结帧：没有内容、编号与用量，不抹掉已有的
                CommonResult.success(new AiMindMapGenerateRespVO().setContent(""))));

        AiWorkflowNodeContext context = context(7L, "mindmap", "{\"modelId\":8,\"prompt\":\"关于{{start.q}}\"}");
        Map<String, Object> outputs = handler.execute(context, handler.buildInputs(context)).getOutputs();
        ArgumentCaptor<AiMindMapGenerateReqVO> captor = ArgumentCaptor.forClass(AiMindMapGenerateReqVO.class);
        verify(mindMapService).generateMindMap(captor.capture(), eq(7L));
        assertEquals("关于猫", captor.getValue().getPrompt());
        assertEquals(60L, outputs.get("mindMapId"));
        assertEquals("# 猫\n## 习性", outputs.get("text"));
        assertEquals(15L, ((Map<?, ?>) outputs.get("usage")).get("totalTokens"));

        // 错误帧：节点失败
        when(mindMapService.generateMindMap(any(AiMindMapGenerateReqVO.class), eq(1L))).thenReturn(Flux.just(
                CommonResult.error(1_040_001_003, "操作失败，该模型的模型类型不正确")));
        AiWorkflowNodeContext errorContext = context(1L, "mindmap", "{\"modelId\":9,\"prompt\":\"p\"}");
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(errorContext, handler.buildInputs(errorContext)));
        assertEquals("思维导图生成失败：操作失败，该模型的模型类型不正确", ex.getMessage());

        // 正文为空白：节点失败，带上思维导图记录编号
        when(mindMapService.generateMindMap(any(AiMindMapGenerateReqVO.class), eq(2L))).thenReturn(Flux.just(
                CommonResult.success(new AiMindMapGenerateRespVO().setId(61L).setContent(" \n"))));
        AiWorkflowNodeContext blankContext = context(2L, "mindmap", "{\"modelId\":8,\"prompt\":\"p\"}");
        ex = assertThrows(ServiceException.class, () -> handler.execute(blankContext, handler.buildInputs(blankContext)));
        assertEquals("思维导图生成失败：没有返回内容（思维导图记录 61）", ex.getMessage());
    }

    // ========== 超时、重试 ==========

    @Test
    public void testTimeoutAndRetries() {
        List<Object[]> cases = Arrays.asList(
                new Object[]{new AiWorkflowOcrNodeHandler(), 120, 600},
                new Object[]{new AiWorkflowAsrNodeHandler(), 120, 600},
                new Object[]{new AiWorkflowSpeechNodeHandler(), 300, 1800},
                new Object[]{new AiWorkflowVideoNodeHandler(), 1800, 3600},
                new Object[]{new AiWorkflowMusicNodeHandler(), 600, 1800},
                new Object[]{new AiWorkflowMindMapNodeHandler(), 120, 300});
        for (Object[] item : cases) {
            AiWorkflowNodeHandler handler = (AiWorkflowNodeHandler) item[0];
            assertEquals(item[1], handler.getTimeoutSeconds(context(1L, "x", "{}").getNode()));
            assertEquals(item[2], handler.getTimeoutSeconds(context(1L, "x", "{\"timeoutSeconds\":99999}").getNode()));
            // 每次提交、调用都会计费：不重试
            assertEquals(0, handler.getMaxRetries(context(1L, "x", "{\"maxRetries\":2}").getNode()));
        }
    }

    // ========== 辅助 ==========

    private void inject(Object handler, String field, Object service) {
        ReflectionTestUtils.setField(handler, field, service);
        if (ReflectionTestUtils.getField(handler, "validator") == null) {
            ReflectionTestUtils.setField(handler, "validator", validator);
        }
        if (hasField(handler, "aiProperties")) {
            ReflectionTestUtils.setField(handler, "aiProperties", aiProperties);
        }
    }

    private static boolean hasField(Object target, String field) {
        try {
            target.getClass().getDeclaredField(field);
            return true;
        } catch (NoSuchFieldException ex) {
            return false;
        }
    }

    private static Throwable runAndInterrupt(AiWorkflowNodeHandler handler, AiWorkflowNodeContext context) throws Exception {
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
        return error.get();
    }

    private static AiModelDO model(Long id, AiModelTypeEnum type) {
        AiModelDO model = new AiModelDO();
        model.setId(id);
        model.setName("model-" + id);
        model.setType(type.getType());
        model.setPlatform("OpenAI");
        return model;
    }

    private static AiSpeechDO speech(Long id, AiSpeechStatusEnum status) {
        AiSpeechDO speech = new AiSpeechDO();
        speech.setId(id);
        speech.setStatus(status.getStatus());
        speech.setFormat("wav");
        if (status == AiSpeechStatusEnum.SUCCESS) {
            speech.setAudioUrl("https://f/speech-" + id + ".wav");
        }
        return speech;
    }

    private static AiVideoDO video(Long id, AiVideoStatusEnum status) {
        AiVideoDO video = new AiVideoDO();
        video.setId(id);
        video.setStatus(status.getStatus());
        video.setDuration(5);
        if (status == AiVideoStatusEnum.SUCCESS) {
            video.setVideoUrl("https://f/video-" + id + ".mp4");
        }
        return video;
    }

    private static AiMusicDO music(Long id, AiMusicStatusEnum status, String clipId) {
        AiMusicDO music = new AiMusicDO();
        music.setId(id);
        music.setStatus(status.getStatus());
        music.setClipId(clipId);
        music.setProviderId(9L);
        music.setTaskId("t1");
        music.setTitle("title-" + id);
        music.setDuration(120.5);
        if (status == AiMusicStatusEnum.SUCCESS) {
            music.setAudioUrl("https://f/music-" + id + ".mp3");
        }
        return music;
    }

    private static AiWorkflowNodeContext context(Long userId, String type, String config) {
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("q", "猫");
        start.put("image", " https://a.png ");
        start.put("urls", Arrays.asList("https://a.png", " https://b.png "));
        Map<String, Object> state = new HashMap<>();
        state.put("start", start);
        return new AiWorkflowNodeContext(1L, 1L, userId,
                new AiWorkflowRunGraph.Node(type + "_1", type, null, JSONObject.parseObject(config)), state);
    }

}
