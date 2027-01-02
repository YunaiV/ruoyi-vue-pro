package cn.iocoder.yudao.module.survey.service.ocr;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyOcrStatusRespVO;
import cn.iocoder.yudao.module.survey.dal.redis.ocr.SurveyOcrRateLimitRedisDAO;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrAutoConfiguration;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClientFactory;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.OCR_RATE_LIMIT;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyOcrServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyOcrServiceImpl.class, SurveyOcrRateLimitRedisDAO.class, SurveyOcrAutoConfiguration.class})
public class SurveyOcrServiceImplTest extends BaseRedisUnitTest {

    private static final Long SURVEY_ID = 1024L;
    private static final Integer VERSION = 1;

    private static final String JPG_HEADER = "FFD8FF";
    private static final String PNG_HEADER = "89504E470D0A1A0A";

    @Resource
    private SurveyOcrServiceImpl ocrService;
    @Resource
    private SurveyOcrProperties ocrProperties;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoSpyBean
    private SurveyOcrClientFactory ocrClientFactory;
    @MockitoBean
    private SurveyVersionService versionService;

    /**
     * 单测共用一个内存 Redis，用随机的限频对象避免互相影响
     */
    private String rateLimitKey;

    @BeforeEach
    public void setUp() {
        rateLimitKey = "ip:" + IdUtil.fastSimpleUUID();
        ocrProperties.setClient(SurveyOcrClientEnum.MOCK).setMaxImageMb(5).setRateLimitPerMinute(20);
    }

    @Test
    public void testGetConfigStatus() {
        // 调用，并断言：已配置
        assertEquals(new SurveyOcrStatusRespVO().setEnabled(true).setClient("mock").setClientName("Mock 演示模式"),
                ocrService.getConfigStatus());
        assertTrue(ocrService.isEnabled());

        // 调用，并断言：未配置
        ocrProperties.setClient(SurveyOcrClientEnum.NOT_PROVIDE);
        assertEquals(new SurveyOcrStatusRespVO().setEnabled(false).setClient("not_provide").setClientName("未配置"),
                ocrService.getConfigStatus());
        assertFalse(ocrService.isEnabled());
    }

    @Test
    public void testProperties_default() {
        // 调用
        SurveyOcrProperties properties = new SurveyOcrProperties();
        // 断言：默认不启用
        assertEquals(SurveyOcrClientEnum.NOT_PROVIDE, properties.getClient());
        assertEquals(20, properties.getTimeoutSeconds());
        assertEquals(5, properties.getMaxImageMb());
        assertEquals(20, properties.getRateLimitPerMinute());
    }

    @Test
    public void testProperties_toString() {
        // 准备参数
        SurveyOcrProperties properties = new SurveyOcrProperties();
        properties.getBaidu().setApiKey("secret-1").setSecretKey("secret-2");
        properties.getAliyun().setAppCode("secret-3");
        properties.getTencent().setSecretKey("secret-4");
        properties.getVolcengine().setSecretAccessKey("secret-5");
        properties.getDeepseek().setApiKey("secret-6");

        // 调用，并断言：不输出密钥
        assertFalse(properties.toString().contains("secret-"));
    }

    @Test
    public void testRecognize_notProvide() {
        // mock 方法
        ocrProperties.setClient(SurveyOcrClientEnum.NOT_PROVIDE);

        // 调用，并断言异常
        assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(PNG_HEADER, 100),
                "png", rateLimitKey), OCR_NOT_CONFIGURED);
        assertServiceException(() -> ocrClientFactory.getDefaultClient().recognize(new SurveyOcrRequestDTO()),
                OCR_NOT_CONFIGURED);
    }

    @Test
    public void testRecognize_mock() {
        for (SurveyOcrSceneEnum scene : SurveyOcrSceneEnum.values()) {
            // 调用
            SurveyOcrRecognizeRespVO respVO = ocrService.recognize(scene, buildImage(PNG_HEADER, 100), "png", rateLimitKey);
            // 断言：返回场景的全部字段
            assertEquals(scene.getCode(), respVO.getScene());
            assertEquals("mock", respVO.getClient());
            assertEquals(scene.getFields(), new ArrayList<>(respVO.getFields().keySet()));
            assertFalse(respVO.getRawText().isEmpty());
        }
    }

    @Test
    public void testRecognize_mockIdCard() {
        // 调用
        Map<String, String> fields = ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(PNG_HEADER, 100),
                "png", rateLimitKey).getFields();
        // 断言
        assertEquals("张三", fields.get("name"));
        assertEquals("110101199001011234", fields.get("idNumber"));
        assertEquals("男", fields.get("gender"));
        assertEquals("汉", fields.get("nation"));
        assertEquals("1990-01-01", fields.get("birthDate"));
        assertEquals("北京市朝阳区建国路 88 号", fields.get("address"));
    }

    @Test
    public void testRecognize_request() {
        // mock 方法
        SurveyOcrClient client = mock(SurveyOcrClient.class);
        doReturn(client).when(ocrClientFactory).getDefaultClient();
        when(client.recognize(any())).thenReturn(new SurveyOcrResultDTO().setScene(SurveyOcrSceneEnum.GENERAL_TEXT)
                .setClient(SurveyOcrClientEnum.BAIDU));
        // 准备参数
        byte[] image = buildImage(JPG_HEADER, 100);

        // 调用：扩展名不区分大小写
        ocrService.recognize(SurveyOcrSceneEnum.GENERAL_TEXT, image, "JPG", rateLimitKey);
        // 断言：Base64 与原图一致
        ArgumentCaptor<SurveyOcrRequestDTO> captor = ArgumentCaptor.forClass(SurveyOcrRequestDTO.class);
        verify(client).recognize(captor.capture());
        assertEquals(SurveyOcrSceneEnum.GENERAL_TEXT, captor.getValue().getScene());
        assertArrayEquals(image, captor.getValue().getImageBytes());
        assertArrayEquals(image, Base64.decode(captor.getValue().getImageBase64()));
        assertEquals("image/jpeg", captor.getValue().getMimeType());
        assertFalse(captor.getValue().toString().contains(captor.getValue().getImageBase64()));
    }

    @Test
    public void testRecognize_imageSize() {
        // mock 方法
        ocrProperties.setMaxImageMb(1);
        int maxSize = 1024 * 1024;

        // 调用，并断言：等于上限时允许
        assertNotNull(ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(PNG_HEADER, maxSize), "png", rateLimitKey));

        // 调用，并断言异常：超过上限、内容为空
        assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(PNG_HEADER, maxSize + 1),
                "png", rateLimitKey), OCR_IMAGE_INVALID, "图片不能超过 1 MB");
        assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, new byte[0], "png", rateLimitKey),
                OCR_IMAGE_INVALID, "图片内容为空");
        assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, null, "png", rateLimitKey),
                OCR_IMAGE_INVALID, "图片内容为空");
    }

    @Test
    public void testRecognize_imageType() {
        // 准备参数
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);

        // 调用，并断言：支持的图片
        assertNotNull(recognize("FFD8FF", "jpeg"));
        assertNotNull(recognize("424D", "bmp"));
        assertNotNull(recognize("524946460000000057454250", "webp"));

        // 调用，并断言异常：不支持的扩展名，包括真实的 GIF、PDF
        for (String extension : Arrays.asList("svg", "html", "gif", "pdf", "", null)) {
            assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, svg, extension, rateLimitKey),
                    OCR_IMAGE_INVALID, "仅支持 JPG、PNG、WEBP、BMP 图片");
        }

        // 调用，并断言异常：伪造扩展名
        assertServiceException(() -> ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, svg, "jpg", rateLimitKey),
                SHARE_UPLOAD_INVALID, "不允许上传包含脚本的文件");
        assertServiceException(() -> recognize(PNG_HEADER, "jpg"), SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
    }

    @Test
    public void testRecognize_rateLimited() {
        // mock 方法
        ocrProperties.setRateLimitPerMinute(2);
        // 准备参数
        String key = String.format(OCR_RATE_LIMIT, rateLimitKey);

        // 调用
        recognize(PNG_HEADER, "png");
        recognize(PNG_HEADER, "png");
        // 断言：计数在 60 秒后过期
        assertEquals("2", stringRedisTemplate.opsForValue().get(key));
        Long expire = stringRedisTemplate.getExpire(key);
        assertTrue(expire > 0 && expire <= 60);

        // 调用，并断言异常：达到上限，不再调用服务商
        assertServiceException(() -> recognize(PNG_HEADER, "png"), OCR_RATE_LIMITED);
        verify(ocrClientFactory, times(2)).getDefaultClient();

        // 调用，并断言：不影响其它用户
        assertNotNull(ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(PNG_HEADER, 100), "png",
                "user:" + IdUtil.fastSimpleUUID()));
    }

    @Test
    public void testRecognizeQuestion_success() {
        // mock 方法
        mockQuestion(new SurveyQuestion().setKey("q_upload").setType("upload").setProps(buildOcrProps(true, "bank_card")));

        // 调用
        SurveyOcrRecognizeRespVO respVO = ocrService.recognizeQuestion(SURVEY_ID, VERSION, "q_upload", buildFile(), rateLimitKey, null);
        // 断言：场景取自题目配置
        assertEquals("bank_card", respVO.getScene());
        assertEquals("借记卡", respVO.getFields().get("cardType"));
    }

    @Test
    public void testRecognizeQuestion_invalid() {
        // mock 方法
        mockQuestion(new SurveyQuestion().setKey("q_none").setType("upload"),
                new SurveyQuestion().setKey("q_disabled").setType("upload").setProps(buildOcrProps(false, "id_card")),
                new SurveyQuestion().setKey("q_scene").setType("upload").setProps(buildOcrProps(true, "passport")),
                new SurveyQuestion().setKey("q_subform").setType("subform").setChildren(Collections.singletonList(
                        new SurveyQuestion().setKey("q_child").setType("input_text").setProps(buildOcrProps(true, "id_card")))));

        // 调用，并断言异常：没有开启、场景不正确、子题与不存在的题目
        for (String questionKey : Arrays.asList("q_none", "q_disabled", "q_scene", "q_child", "q_unknown")) {
            assertServiceException(() -> ocrService.recognizeQuestion(SURVEY_ID, VERSION, questionKey, buildFile(), rateLimitKey, null),
                    OCR_QUESTION_INVALID);
        }
        verify(ocrClientFactory, never()).getDefaultClient();
    }

    @Test
    public void testRecognizeQuestion_imageSize() throws IOException {
        // mock 方法
        mockQuestion(new SurveyQuestion().setKey("q_upload").setType("upload").setProps(buildOcrProps(true, "id_card")));
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(5 * 1024 * 1024 + 1L);

        // 调用，并断言异常
        assertServiceException(() -> ocrService.recognizeQuestion(SURVEY_ID, VERSION, "q_upload", file, rateLimitKey, null),
                OCR_IMAGE_INVALID, "图片不能超过 5 MB");
        // 断言：没有读取图片内容
        verify(file, never()).getBytes();
    }

    @Test
    public void testRecognizeQuestion_surveyRateLimited() {
        // mock 方法
        ocrProperties.setRateLimitPerMinute(1);
        Long surveyId = RandomUtil.randomLong(1, Long.MAX_VALUE);
        when(versionService.getSchema(eq(surveyId), eq(VERSION))).thenReturn(new SurveySchema().setQuestions(Collections.singletonList(
                new SurveyQuestion().setKey("q_upload").setType("upload").setProps(buildOcrProps(true, "id_card")))));

        // 调用，并断言
        assertNotNull(recognizeQuestion(surveyId, rateLimitKey, 2));

        // 调用，并断言异常：单个 IP 达到上限后，不再占用问卷的次数
        assertServiceException(() -> recognizeQuestion(surveyId, rateLimitKey, 2), OCR_RATE_LIMITED);
        // 断言
        assertEquals("1", stringRedisTemplate.opsForValue().get(String.format(OCR_RATE_LIMIT, "survey:" + surveyId)));

        // 调用，并断言：更换 IP 后可以继续识别
        assertNotNull(recognizeQuestion(surveyId, "ip:" + IdUtil.fastSimpleUUID(), 2));

        // 调用，并断言异常：更换 IP 也不能超过问卷的上限
        assertServiceException(() -> recognizeQuestion(surveyId, "ip:" + IdUtil.fastSimpleUUID(), 2), OCR_RATE_LIMITED);

        // 调用，并断言：不限制问卷的次数
        assertNotNull(recognizeQuestion(surveyId, "user:" + IdUtil.fastSimpleUUID(), null));
    }

    private SurveyOcrRecognizeRespVO recognizeQuestion(Long surveyId, String key, Integer surveyMaxCount) {
        return ocrService.recognizeQuestion(surveyId, VERSION, "q_upload", buildFile(), key, surveyMaxCount);
    }

    private SurveyOcrRecognizeRespVO recognize(String header, String extension) {
        return ocrService.recognize(SurveyOcrSceneEnum.ID_CARD, buildImage(header, 100), extension, rateLimitKey);
    }

    private void mockQuestion(SurveyQuestion... questions) {
        when(versionService.getSchema(eq(SURVEY_ID), eq(VERSION)))
                .thenReturn(new SurveySchema().setQuestions(Arrays.asList(questions)));
    }

    private static Map<String, Object> buildOcrProps(boolean enabled, String scene) {
        return MapUtil.of("ocr", MapUtil.builder("enabled", (Object) enabled).put("scene", scene).build());
    }

    private static MockMultipartFile buildFile() {
        return new MockMultipartFile("file", "证件.png", "image/png", buildImage(PNG_HEADER, 100));
    }

    /**
     * 构建指定大小的图片，内容以文件头开始，其余补空字节
     */
    private static byte[] buildImage(String header, int size) {
        return Arrays.copyOf(HexUtil.decodeHex(header), size);
    }

}
