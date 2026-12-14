package cn.iocoder.yudao.module.ai1.service.model;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelCapabilityHintRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model.AiModelTestRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelCapabilityEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.AiModelFactory;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.speech.AiSpeechModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.tencent.api.TencentTtsApi;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrException;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.AiRerankException;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import com.alibaba.cloud.ai.document.DocumentWithScore;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.volcengine.ark.runtime.service.ArkService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.image.ImageModel;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiModelServiceImpl} 的单元测试类
 *
 * 按能力分块：创建、更新、删除模型，保存参数校验，模型校验，查询，以及对话、向量、绘图、文字识别、语音合成客户端与模型测试
 *
 * 重点：
 * 1. 输入模态 inputModalities 按前端传入的数组原样保存，后端不做规范化
 * 2. 模型的供应商、类型不可变；平台必须与供应商一致；被 Agent／知识库引用时不允许删除；供应商禁用后的模型被过滤
 * 3. 思考配置整体提交；null 或档位为空表示未配置，创建不写入、更新由 updateForSave 同一条 UPDATE 清空，非空整体替换
 * 4. 获取绘图、文字识别客户端前，校验模型的平台与供应商的平台一致；管理保存时不创建客户端
 *
 * @author 芋道源码
 */
public class AiModelServiceImplTest extends BaseMockitoUnitTest {

    private static final Long MODEL_ID = 1L;
    private static final Long PROVIDER_ID = 2L;
    private static final Long DISABLED_PROVIDER_ID = 3L;
    private static final String API_KEY = "sk-secret-123456";
    private static final String URL = "http://127.0.0.1";

    private static final String LEVEL_PATTERN_INVALID = "思考档位值只能包含小写字母、数字、下划线、中划线，长度 1~32";
    private static final String DEFAULT_LEVEL_INVALID = "默认思考档位必须在档位数组中；清空时不能提交默认档位";

    @InjectMocks
    private AiModelServiceImpl modelService;

    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiKnowledgeService knowledgeService;

    @Mock
    private AiModelProviderService modelProviderService;
    @Mock
    private AiAgentService agentService;
    @Mock
    private AiModelFactory modelFactory;

    @BeforeAll
    public static void initTableInfo() {
        // LambdaQueryWrapperX、LambdaUpdateWrapper 需要实体的表信息才能解析列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AiModelDO.class);
    }

    // ========== 创建模型 ==========

    @Test
    public void testCreateModel_inputModalities() {
        // 准备参数：顺序、重复按前端原样
        List<String> inputModalities = asList("image", "text");
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setInputModalities(inputModalities);
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.createModel(reqVO);
        // 断言
        ArgumentCaptor<AiModelDO> modelCaptor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).insert(modelCaptor.capture());
        assertEquals(inputModalities, modelCaptor.getValue().getInputModalities());
    }

    @Test
    public void testCreateModel_platformMismatchProvider() {
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));

        // 模型填 deepseek，供应商是 openai
        AiModelSaveReqVO reqVO = buildPlatformSaveReqVO(AiPlatformEnum.DEEPSEEK);
        assertServiceException(() -> modelService.createModel(reqVO), MODEL_PLATFORM_NOT_MATCH_PROVIDER,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        verify(modelMapper, never()).insert(any(AiModelDO.class));
    }

    @Test
    public void testCreateModel_platformMatchProvider() {
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));

        modelService.createModel(buildPlatformSaveReqVO(AiPlatformEnum.OPENAI));
        verify(modelMapper).insert(any(AiModelDO.class));
    }

    @Test
    public void testCreateModel_embeddingAnyPlatform() {
        // 向量模型由用户自行选择平台：保存时不按平台清单拦截，平台能力由运行时校验
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.DEEPSEEK, CommonStatusEnum.ENABLE));
        AiModelSaveReqVO reqVO = buildPlatformSaveReqVO(AiPlatformEnum.DEEPSEEK);
        reqVO.setType(AiModelTypeEnum.EMBEDDING.getType());

        modelService.createModel(reqVO);
        verify(modelMapper).insert(any(AiModelDO.class));
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testCreateModel_ocrClearChatFields() {
        // mock 方法
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID, AiPlatformEnum.BAIDU, CommonStatusEnum.ENABLE));
        // 准备参数：带上对话参数
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setName("百度高精度");
        reqVO.setModel("accurate_basic");
        reqVO.setPlatform(AiPlatformEnum.BAIDU.getPlatform());
        reqVO.setType(AiModelTypeEnum.OCR.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setTemperature(0.8);
        reqVO.setMaxOutputTokens(4096);
        reqVO.setInputModalities(Collections.singletonList("image"));

        // 调用
        modelService.createModel(reqVO);
        // 断言：对话参数归一为 null
        ArgumentCaptor<AiModelDO> captor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).insert(captor.capture());
        AiModelDO model = captor.getValue();
        assertEquals("accurate_basic", model.getModel());
        assertNull(model.getTemperature());
        assertNull(model.getMaxOutputTokens());
        assertNull(model.getInputModalities());
        assertNull(model.getReasoningConfig());
        // 断言：保存时不创建 OcrModel
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testCreateModel_ocrReservedConfig() {
        // mock 方法：平台暂不支持文字识别
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));
        // 准备参数
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setName("预留");
        reqVO.setModel("gpt-4o");
        reqVO.setPlatform(AiPlatformEnum.OPENAI.getPlatform());
        reqVO.setType(AiModelTypeEnum.OCR.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        modelService.createModel(reqVO);
        // 断言：管理保存允许预留配置，不创建 OcrModel；运行时由 getOcrModel 校验
        verify(modelMapper).insert(any(AiModelDO.class));
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testCreateModel_reasoningNull() {
        // 准备参数：不提交思考配置
        AiModelSaveReqVO reqVO = buildSaveReqVO(null);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.createModel(reqVO);
        // 断言：不写入
        assertNull(captureInsert().getReasoningConfig());
    }

    @Test
    public void testCreateModel_reasoningEmpty() {
        // 准备参数：档位为空视为未配置
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setReasoningConfig(buildEmptyReasoningConfig());
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.createModel(reqVO);
        // 断言：空配置不留在实体上
        assertNull(captureInsert().getReasoningConfig());
    }

    @Test
    public void testCreateModel_reasoningConfigured() {
        // 准备参数
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(null);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.createModel(reqVO);
        // 断言：转换成 DO 整体写入，档位保持提交的顺序
        AiModelDO model = captureInsert();
        assertEquals(buildReasoningConfig(), model.getReasoningConfig());
        assertEquals(asList("off", "high"), levelNames(model.getReasoningConfig()));
    }

    @Test
    public void testCreateModel_reasoningPlatformMismatch() {
        // 准备参数：模型是 DeepSeek，API 密钥是 OpenAI
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(null);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.OPENAI);

        // 调用，并断言异常
        assertServiceException(() -> modelService.createModel(reqVO), MODEL_PLATFORM_NOT_MATCH_PROVIDER,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        // 断言
        verify(modelMapper, never()).insert(any(AiModelDO.class));
    }

    @Test
    public void testCreateModel_unconfiguredPlatformMismatchRejected() {
        // 准备参数：未配置思考时，同样要求模型平台与供应商平台一致
        AiModelSaveReqVO reqVO = buildSaveReqVO(null);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.OPENAI);

        // 调用，并断言异常：拒绝，不写库
        assertServiceException(() -> modelService.createModel(reqVO), MODEL_PLATFORM_NOT_MATCH_PROVIDER,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        // 断言
        verify(modelMapper, never()).insert(any(AiModelDO.class));
    }

    @Test
    public void testCreateModel_reasoningUnsupportedPlatform() {
        // 准备参数：Stability AI 不支持思考配置
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(null).setPlatform(AiPlatformEnum.STABILITYAI.getPlatform());
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.STABILITYAI);

        // 调用，并断言异常
        assertServiceException(() -> modelService.createModel(reqVO), MODEL_REASONING_PLATFORM_NOT_SUPPORTED,
                AiPlatformEnum.STABILITYAI.getPlatform());
    }

    // ========== 更新模型 ==========

    @Test
    public void testUpdateModel_inputModalities() {
        // mock 数据：库里原有 image、video
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.CHAT.getType())
                .setInputModalities(asList("text", "image", "video")));
        // 准备参数：前端只传 text
        List<String> inputModalities = asList("text");
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setInputModalities(inputModalities);
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：直接采用前端数组，不合并库里旧值
        ArgumentCaptor<AiModelDO> modelCaptor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).updateForSave(modelCaptor.capture());
        assertEquals(inputModalities, modelCaptor.getValue().getInputModalities());
    }

    @Test
    public void testUpdateModel_providerCannotChange() {
        mockModel(AiModelTypeEnum.CHAT);

        // 准备参数：同类型模型改挂到其他供应商
        AiModelSaveReqVO reqVO = buildUpdateReqVO(PROVIDER_ID + 1, AiModelTypeEnum.CHAT);
        assertServiceException(() -> modelService.updateModel(reqVO), MODEL_NOT_BELONG_PROVIDER);
        // 断言：未校验新供应商，也未更新
        verifyNoInteractions(modelProviderService, agentService, knowledgeService);
        verify(modelMapper, never()).updateForSave(any());
    }

    @Test
    public void testUpdateModel_typeCannotChange() {
        mockModel(AiModelTypeEnum.CHAT);

        assertServiceException(() -> modelService.updateModel(buildUpdateReqVO(PROVIDER_ID, AiModelTypeEnum.EMBEDDING)),
                MODEL_TYPE_UPDATE_NOT_ALLOWED);
        // 断言：类型直接不可变，不查询引用、不校验供应商，也未更新
        verifyNoInteractions(modelProviderService, agentService, knowledgeService);
        verify(modelMapper, never()).updateForSave(any());
    }

    @Test
    public void testUpdateModel_sameTypeDoesNotCheckReferences() {
        mockModel(AiModelTypeEnum.CHAT);
        mockProvider(PROVIDER_ID, AiPlatformEnum.OPENAI);

        modelService.updateModel(buildUpdateReqVO(PROVIDER_ID, AiModelTypeEnum.CHAT));
        // 断言：改名等操作不查询引用
        verifyNoInteractions(agentService, knowledgeService);
        verify(modelMapper).updateForSave(any());
    }

    @Test
    public void testUpdateModel_platformMismatchProvider() {
        when(modelMapper.selectById(10L)).thenReturn(new AiModelDO().setId(10L).setProviderId(PROVIDER_ID)
                .setType(AiModelTypeEnum.CHAT.getType()).setPlatform(AiPlatformEnum.OPENAI.getPlatform()));
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));

        AiModelSaveReqVO reqVO = buildPlatformSaveReqVO(AiPlatformEnum.DEEPSEEK);
        reqVO.setId(10L);
        assertServiceException(() -> modelService.updateModel(reqVO), MODEL_PLATFORM_NOT_MATCH_PROVIDER,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        verify(modelMapper, never()).updateForSave(any());
    }

    @Test
    public void testUpdateModel_ocrClearChatFields() {
        // mock 数据
        when(modelMapper.selectById(MODEL_ID)).thenReturn(new AiModelDO().setId(MODEL_ID).setProviderId(PROVIDER_ID)
                .setType(AiModelTypeEnum.OCR.getType()));
        // mock 方法
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID, AiPlatformEnum.BYTEDANCE, CommonStatusEnum.ENABLE));
        // 准备参数：带上对话参数
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setId(MODEL_ID);
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setName("火山通用");
        reqVO.setPlatform(AiPlatformEnum.BYTEDANCE.getPlatform());
        reqVO.setType(AiModelTypeEnum.OCR.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setTemperature(0.5);
        reqVO.setMaxOutputTokens(1024);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：对话参数归一为 null
        ArgumentCaptor<AiModelDO> captor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).updateForSave(captor.capture());
        assertEquals(MODEL_ID, captor.getValue().getId());
        assertNull(captor.getValue().getTemperature());
        assertNull(captor.getValue().getMaxOutputTokens());
        // 断言：保存时不创建 OcrModel
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testUpdateModel_reasoningNull_clears() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据：库里已配置思考
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(buildConfiguredModel(id));
        // 准备参数：不提交思考配置，与创建一致视为未配置
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setName("改名");
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：普通字段与思考配置置空在同一条 UPDATE
        AiModelDO entity = assertUpdateForSave(1);
        assertEquals("改名", entity.getName());
        assertNull(entity.getReasoningConfig());
    }

    @Test
    public void testUpdateModel_nullableFieldsCleared() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据：库里原有简介、图标、温度等
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.EMBEDDING.getType()).setDescription("旧简介").setTemperature(0.5));
        // 准备参数：可空字段全部不提交，表示清空；模型改为向量类型，它不要求 Token 上限
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setType(AiModelTypeEnum.EMBEDDING.getType())
                .setContextTokens(null).setMaxOutputTokens(null);
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：与普通字段同一条 UPDATE，显式置空（updateById 会忽略 null，导致旧值残留）
        assertUpdateForSave(1);
        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).update(any(AiModelDO.class), wrapperCaptor.capture());
        String sqlSet = ((LambdaUpdateWrapper<AiModelDO>) wrapperCaptor.getValue()).getSqlSet();
        for (String column : List.of("description=", "icon_url=", "temperature=", "top_p=", "top_k=", "context_tokens=", "max_output_tokens=",
                "input_modalities=", "reasoning_config=")) {
            assertTrue(sqlSet.contains(column), column + " -> " + sqlSet);
        }
    }

    @Test
    public void testUpdateModel_nullableFieldsKeptWhenSubmitted() {
        mockUpdateForSaveCallRealMethod();
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.CHAT.getType()));
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setDescription("新简介").setTemperature(0.7).setMaxOutputTokens(1024);
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        modelService.updateModel(reqVO);

        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).update(any(AiModelDO.class), wrapperCaptor.capture());
        String sqlSet = ((LambdaUpdateWrapper<AiModelDO>) wrapperCaptor.getValue()).getSqlSet();
        // 提交了值的字段不置空，由实体的非 null 字段更新
        assertFalse(sqlSet.contains("description="), sqlSet);
        assertFalse(sqlSet.contains("temperature="), sqlSet);
        assertFalse(sqlSet.contains("max_tokens="), sqlSet);
        assertTrue(sqlSet.contains("icon_url="), sqlSet);
    }

    @Test
    public void testUpdateModel_reasoningEmpty_clears() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.CHAT.getType()));
        // 准备参数：档位为空表示清空思考配置
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setReasoningConfig(buildEmptyReasoningConfig());
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：实体上思考配置为 null，该列只由 wrapper 置空一次，普通字段保留
        AiModelDO entity = assertUpdateForSave(1);
        assertNull(entity.getReasoningConfig());
        assertEquals(reqVO.getName(), entity.getName());
    }

    @Test
    public void testUpdateModel_reasoningConfigured_replaces() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.CHAT.getType()));
        // 准备参数
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(id);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：思考配置随实体整体替换，wrapper 不置空
        AiModelDO entity = assertUpdateForSave(0);
        assertEquals(buildReasoningConfig(), entity.getReasoningConfig());
    }

    @Test
    public void testUpdateModel_reasoningReordered_replaces() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据：库里已配置思考
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(buildConfiguredModel(id));
        // 准备参数：只调整档位顺序
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(id);
        Collections.reverse(reqVO.getReasoningConfig().getLevels());
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：按新顺序整体替换
        AiModelDO entity = assertUpdateForSave(0);
        assertEquals(asList("high", "off"), levelNames(entity.getReasoningConfig()));
        assertEquals("high", entity.getReasoningConfig().getDefaultLevel());
    }

    @Test
    public void testUpdateModel_reasoningPlatformMismatch() {
        // mock 数据
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setType(AiModelTypeEnum.CHAT.getType()));
        // 准备参数：提交思考配置，但换成另一个平台的 API 密钥
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(id);
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.ZHIPU);

        // 调用，并断言异常：拒绝，不写库
        assertServiceException(() -> modelService.updateModel(reqVO), MODEL_PLATFORM_NOT_MATCH_PROVIDER,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.ZHIPU.getPlatform());
        // 断言
        verify(modelMapper, never()).updateForSave(any(AiModelDO.class));
    }

    @Test
    public void testUpdateModel_reasoningEmptyPlatformNotSupported_clears() {
        mockUpdateForSaveCallRealMethod();
        // mock 数据：库里已配置思考
        Long id = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(buildConfiguredModel(id));
        // 准备参数：同时改成不支持的平台，并提交空档位清空思考配置
        AiModelSaveReqVO reqVO = buildSaveReqVO(id).setPlatform(AiPlatformEnum.ANTHROPIC.getPlatform())
                .setReasoningConfig(buildEmptyReasoningConfig());
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.ANTHROPIC);

        // 调用
        modelService.updateModel(reqVO);
        // 断言：清空时不做平台校验，走单条 UPDATE
        assertNull(assertUpdateForSave(1).getReasoningConfig());
    }

    // ========== 删除模型 ==========

    @Test
    public void testDeleteModel_usedByAgent() {
        mockModel(AiModelTypeEnum.CHAT);
        when(agentService.getAgentCountByModelIds(Collections.singleton(MODEL_ID))).thenReturn(1L);

        assertServiceException(() -> modelService.deleteModel(MODEL_ID), MODEL_USED_BY_AGENT);
        verify(modelMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testDeleteModel_usedByKnowledge() {
        mockModel(AiModelTypeEnum.EMBEDDING);
        when(agentService.getAgentCountByModelIds(Collections.singleton(MODEL_ID))).thenReturn(0L);
        when(knowledgeService.getKnowledgeCountByModelId(MODEL_ID)).thenReturn(1L);

        assertServiceException(() -> modelService.deleteModel(MODEL_ID), MODEL_USED_BY_KNOWLEDGE);
        verify(modelMapper, never()).deleteById(any(Long.class));
    }

    @Test
    public void testDeleteModel_success() {
        mockModel(AiModelTypeEnum.CHAT);
        when(agentService.getAgentCountByModelIds(Collections.singleton(MODEL_ID))).thenReturn(0L);
        when(knowledgeService.getKnowledgeCountByModelId(MODEL_ID)).thenReturn(0L);

        modelService.deleteModel(MODEL_ID);
        verify(modelMapper).deleteById(MODEL_ID);
    }

    // ========== 保存参数校验、VO 与 DO 转换 ==========

    @Test
    public void testSaveReqVO_inputModalitiesValid() {
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setInputModalities(asList("text", "image", "video"));

        // 合法枚举值通过
        assertDoesNotThrow(() -> ValidationUtils.validate(reqVO));
    }

    @Test
    public void testSaveReqVO_inputModalitiesInvalid() {
        // 准备参数：audio 不在枚举中
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setInputModalities(asList("text", "audio"));

        // 调用，并断言异常：@InEnum 拒绝非法值
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(reqVO));
    }

    @Test
    public void testCreateModel_chatTokenLimitRequired() {
        // 对话模型：上下文窗口、输出上限缺一不可
        when(modelProviderService.validateModelProvider(100L)).thenReturn(buildProvider(100L, AiPlatformEnum.DEEPSEEK, CommonStatusEnum.ENABLE));

        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setContextTokens(null)), MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setMaxOutputTokens(null)), MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        // 0、负数同样不行：历史数据里的 0 在下次保存时必须改成正数
        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setMaxOutputTokens(0)), MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setContextTokens(0)), MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setContextTokens(-1)), MODEL_CHAT_TOKEN_LIMIT_REQUIRED);
        verify(modelMapper, never()).insert(any(AiModelDO.class));
    }

    @Test
    public void testCreateModel_chatTokenLimitExceedContext() {
        // 输出上限必须小于上下文窗口（等于也不行：输出占满窗口时没有输入预算）
        when(modelProviderService.validateModelProvider(100L)).thenReturn(buildProvider(100L, AiPlatformEnum.DEEPSEEK, CommonStatusEnum.ENABLE));

        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setContextTokens(8000).setMaxOutputTokens(8001)),
                MODEL_CHAT_TOKEN_LIMIT_EXCEED_CONTEXT);
        assertServiceException(() -> modelService.createModel(buildSaveReqVO(null).setContextTokens(8000).setMaxOutputTokens(8000)),
                MODEL_CHAT_TOKEN_LIMIT_EXCEED_CONTEXT);
        verify(modelMapper, never()).insert(any(AiModelDO.class));

        modelService.createModel(buildSaveReqVO(null).setContextTokens(8000).setMaxOutputTokens(7999));
        ArgumentCaptor<AiModelDO> captor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).insert(captor.capture());
        assertEquals(Integer.valueOf(8000), captor.getValue().getContextTokens());
        assertEquals(Integer.valueOf(7999), captor.getValue().getMaxOutputTokens());
    }

    @Test
    public void testCreateModel_nonChatTokenLimitNotRequired() {
        // 其它类型不要求 Token 上限，输出上限保持原有的取值范围（0 合法）；上下文窗口只有对话模型使用，归一为 null
        when(modelProviderService.validateModelProvider(100L)).thenReturn(buildProvider(100L, AiPlatformEnum.DEEPSEEK, CommonStatusEnum.ENABLE));

        modelService.createModel(buildSaveReqVO(null).setType(AiModelTypeEnum.EMBEDDING.getType()).setMaxOutputTokens(0).setContextTokens(16000));

        ArgumentCaptor<AiModelDO> captor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).insert(captor.capture());
        assertEquals(Integer.valueOf(0), captor.getValue().getMaxOutputTokens());
        assertNull(captor.getValue().getContextTokens());
    }

    @Test
    public void testSaveReqVO_numericRanges() {
        // 与前端表单一致：温度 0~2；输入、输出 Token 上限为正数，不设固定的最大值（各模型差别很大）
        assertDoesNotThrow(() -> ValidationUtils.validate(buildSaveReqVO(null).setTemperature(2.0).setMaxOutputTokens(393216).setContextTokens(1048576)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildSaveReqVO(null).setTemperature(2.1)));
        // Top-P 0~1，Top-K 不小于 1；都可不填
        assertDoesNotThrow(() -> ValidationUtils.validate(buildSaveReqVO(null).setTopP(1.0).setTopK(1)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildSaveReqVO(null).setTopP(1.1)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildSaveReqVO(null).setTopK(0)));
        // 参数校验只拦负数：0 对其它模型类型一直是合法输入；对话模型必须为正数，由服务层按类型校验
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildSaveReqVO(null).setMaxOutputTokens(-1)));
        assertDoesNotThrow(() -> ValidationUtils.validate(buildSaveReqVO(null).setType(AiModelTypeEnum.EMBEDDING.getType()).setMaxOutputTokens(0)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildSaveReqVO(null).setModel("m".repeat(101))));
    }

    @Test
    public void testSaveReqVO_reasoningValid() {
        // 纯数字、与 JS 对象原型同名的档位值；不限制档位个数；多层对象、数组都不含 null
        Map<String, Object> thinking = new LinkedHashMap<>();
        thinking.put("type", "enabled");
        thinking.put("budget_tokens", 1024);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("thinking", thinking);
        options.put("tags", asList("a", "b"));
        List<AiModelSaveReqVO.ReasoningLevel> levels = new ArrayList<>();
        for (String level : asList("1", "2", "__proto__", "constructor", "l4", "l5", "l6", "l7", "l8")) {
            levels.add(buildReasoningLevelReqVO(level, options));
        }
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setReasoningConfig(
                new AiModelSaveReqVO.ReasoningConfig().setLevels(levels).setDefaultLevel("2"));

        assertDoesNotThrow(() -> ValidationUtils.validate(reqVO));
        assertDoesNotThrow(() -> ValidationUtils.validate(buildConfiguredReqVO(null)));
    }

    @Test
    public void testSaveReqVO_reasoningClear() {
        // 不提交、清空（默认档位为空）都通过
        assertDoesNotThrow(() -> ValidationUtils.validate(buildSaveReqVO(null)));
        assertDoesNotThrow(() -> ValidationUtils.validate(
                buildSaveReqVO(null).setReasoningConfig(buildEmptyReasoningConfig())));
        assertDoesNotThrow(() -> ValidationUtils.validate(
                buildSaveReqVO(null).setReasoningConfig(buildEmptyReasoningConfig().setDefaultLevel(""))));

        // 调用，并断言异常：清空时提交默认档位；不传档位数组
        assertReasoningInvalid(buildEmptyReasoningConfig().setDefaultLevel("high"), DEFAULT_LEVEL_INVALID);
        assertReasoningInvalid(new AiModelSaveReqVO.ReasoningConfig(), "思考档位数组不能为空，清空请传 []");
    }

    @Test
    public void testSaveReqVO_reasoningLevelInvalid() {
        // 调用，并断言异常：非法字符（含逗号、大写）、超长、空字符串
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off"),
                buildReasoningLevelReqVO("a,b")), LEVEL_PATTERN_INVALID);
        assertReasoningInvalid(buildReasoningConfigReqVO("High", buildReasoningLevelReqVO("High")), LEVEL_PATTERN_INVALID);
        String longLevel = StrUtil.repeat('a', 33);
        assertReasoningInvalid(buildReasoningConfigReqVO(longLevel, buildReasoningLevelReqVO(longLevel)), LEVEL_PATTERN_INVALID);
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off"),
                buildReasoningLevelReqVO("")), LEVEL_PATTERN_INVALID);
        // 调用，并断言异常：档位值为 null、档位为 null、重复
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off"),
                buildReasoningLevelReqVO(null)), "思考档位值不能为空");
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off"), null),
                "思考档位不能为空");
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off"),
                buildReasoningLevelReqVO("off")), "思考档位值不能重复");
    }

    @Test
    public void testSaveReqVO_reasoningDefaultInvalid() {
        // 调用，并断言异常：默认档位为空、不在档位数组中
        assertReasoningInvalid(buildReasoningConfigReqVO().setDefaultLevel(null), DEFAULT_LEVEL_INVALID);
        assertReasoningInvalid(buildReasoningConfigReqVO().setDefaultLevel(""), DEFAULT_LEVEL_INVALID);
        assertReasoningInvalid(buildReasoningConfigReqVO().setDefaultLevel("ultra"), DEFAULT_LEVEL_INVALID);
    }

    @Test
    public void testSaveReqVO_reasoningOptionsInvalid() {
        // 准备参数：顶层值为 null
        Map<String, Object> topNull = new HashMap<>();
        topNull.put("temperature", null);
        // 准备参数：嵌套对象的值为 null
        Map<String, Object> thinking = new HashMap<>();
        thinking.put("type", null);
        Map<String, Object> nestedNull = new HashMap<>();
        nestedNull.put("thinking", thinking);
        // 准备参数：数组元素为 null
        Map<String, Object> arrayNull = new HashMap<>();
        arrayNull.put("stop", asList("a", null));
        // 准备参数：数组内对象的值为 null
        Map<String, Object> item = new HashMap<>();
        item.put("budget", null);
        Map<String, Object> arrayItemNull = new HashMap<>();
        arrayItemNull.put("items", Collections.singletonList(item));

        // 调用，并断言异常
        assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off", null)), "思考参数不能为空");
        for (Map<String, Object> options : asList(topNull, nestedNull, arrayNull, arrayItemNull)) {
            assertReasoningInvalid(buildReasoningConfigReqVO("off", buildReasoningLevelReqVO("off", options)),
                    "思考参数不能包含 null");
        }
    }

    @Test
    public void testSaveReqVO_reasoningJsonNoHelperFields() {
        // 准备参数
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(null);

        // 调用
        JsonNode config = JsonUtils.parseTree(JsonUtils.toJsonString(reqVO)).get("reasoningConfig");
        // 断言：校验方法不会序列化
        assertEquals(new HashSet<>(asList("levels", "defaultLevel")), fieldNames(config));
        assertEquals(new HashSet<>(asList("level", "options")), fieldNames(config.get("levels").get(0)));
    }

    @Test
    public void testCreateModel_reasoningConvertedToDO() {
        // 准备参数：从请求 JSON 反序列化，思考参数含嵌套对象、数组、整数、布尔
        String json = "{\"providerId\":1,\"name\":\"DeepSeek 对话\",\"model\":\"deepseek-chat\",\"platform\":\""
                + AiPlatformEnum.DEEPSEEK.getPlatform() + "\",\"type\":" + AiModelTypeEnum.CHAT.getType()
                + ",\"sort\":1,\"status\":" + CommonStatusEnum.ENABLE.getStatus()
                + ",\"contextTokens\":64096,\"maxOutputTokens\":4096,\"reasoningConfig\":{\"levels\":["
                + "{\"level\":\"off\",\"options\":{\"thinking\":{\"type\":\"disabled\"}}},"
                + "{\"level\":\"1\",\"options\":{\"thinking\":{\"type\":\"enabled\",\"budget_tokens\":1024},"
                + "\"tags\":[\"a\",\"b\"],\"stream_reasoning\":true}}],\"defaultLevel\":\"1\"}}";
        AiModelSaveReqVO reqVO = JsonUtils.parseObject(json, AiModelSaveReqVO.class);
        assertDoesNotThrow(() -> ValidationUtils.validate(reqVO));
        // mock 方法（modelProviderService）
        mockProvider(reqVO.getProviderId(), AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.createModel(reqVO);
        // 断言：BeanUtils 把内部 VO 转换成 DO 的思考配置，档位顺序、默认档位、思考参数的结构和类型不变
        AiModelDO.ReasoningConfig config = captureInsert().getReasoningConfig();
        assertInstanceOf(AiModelDO.ReasoningLevel.class, config.getLevels().get(1));
        assertEquals(asList("off", "1"), levelNames(config));
        assertEquals("1", config.getDefaultLevel());
        Map<String, Object> options = config.getLevels().get(1).getOptions();
        assertEquals(JsonUtils.parseTree(json).get("reasoningConfig").get("levels").get(1).get("options"),
                JsonUtils.parseTree(JsonUtils.toJsonString(options)));
        assertEquals(1024, ((Map<?, ?>) options.get("thinking")).get("budget_tokens"));
        assertEquals(Boolean.TRUE, options.get("stream_reasoning"));
    }

    @Test
    public void testModelRespVO_reasoningConfig() {
        // 准备参数
        AiModelDO model = buildConfiguredModel(randomLongId());

        // 调用：与 AiModelController#getModel 一样，用 BeanUtils 转换
        AiModelRespVO respVO = BeanUtils.toBean(model, AiModelRespVO.class);
        // 断言：转换成 AiModelSaveReqVO 的嵌套类，JSON 结构仍是 {levels:[{level,options}],defaultLevel}，校验方法不输出
        assertInstanceOf(AiModelSaveReqVO.ReasoningLevel.class, respVO.getReasoningConfig().getLevels().get(0));
        assertEquals(JsonUtils.parseTree(JsonUtils.toJsonString(model.getReasoningConfig())),
                JsonUtils.parseTree(JsonUtils.toJsonString(respVO)).get("reasoningConfig"));
    }

    // ========== 校验模型 ==========

    @Test
    public void testValidateChatModel_notBelongProvider() {
        mockModel(AiModelTypeEnum.CHAT);

        assertServiceException(() -> modelService.validateChatModel(PROVIDER_ID + 1, MODEL_ID), MODEL_NOT_BELONG_PROVIDER);
    }

    @Test
    public void testValidateChatModel_notChat() {
        mockModel(AiModelTypeEnum.EMBEDDING);

        assertServiceException(() -> modelService.validateChatModel(PROVIDER_ID, MODEL_ID), MODEL_TYPE_NOT_CHAT);
    }

    @Test
    public void testValidateChatModel_disable() {
        when(modelMapper.selectById(MODEL_ID)).thenReturn(buildModel(AiModelTypeEnum.CHAT)
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        assertServiceException(() -> modelService.validateChatModel(PROVIDER_ID, MODEL_ID), MODEL_DISABLE);
    }

    @Test
    public void testValidateChatModel_success() {
        AiModelDO model = mockModel(AiModelTypeEnum.CHAT);

        assertSame(model, modelService.validateChatModel(PROVIDER_ID, MODEL_ID));
        // 供应商为空时不校验归属，Agent 未单独选供应商
        assertSame(model, modelService.validateChatModel(null, MODEL_ID));
    }

    @Test
    public void testValidateModel_providerDisabled() {
        AiModelDO model = buildModel(11L, DISABLED_PROVIDER_ID);
        when(modelMapper.selectById(11L)).thenReturn(model);
        when(modelProviderService.validateModelProvider(DISABLED_PROVIDER_ID))
                .thenThrow(exception(MODEL_PROVIDER_DISABLE));

        // Agent、知识库已绑定的模型，供应商被禁用后：明确错误，而不是后续取密钥时空指针
        assertServiceException(() -> modelService.validateModel(11L), MODEL_PROVIDER_DISABLE);
        assertServiceException(() -> modelService.validateChatModel(null, 11L), MODEL_PROVIDER_DISABLE);
    }

    @Test
    public void testValidateModel_queriesModelAndProviderOnce() {
        // 同一调用链只查询一次模型、一次供应商（包括获取具体客户端的入口）
        AiModelDO model = buildModel(11L, PROVIDER_ID);
        AiModelProviderDO provider = buildProvider(PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE);
        when(modelMapper.selectById(11L)).thenReturn(model);
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(provider);

        modelService.getChatModel(11L);

        verify(modelMapper, times(1)).selectById(11L);
        verify(modelProviderService, times(1)).validateModelProvider(PROVIDER_ID);
    }

    @Test
    public void testValidateReasoningPlatform_unconfigured() {
        // 准备参数：未配置思考
        AiModelDO model = new AiModelDO().setId(randomLongId()).setProviderId(randomLongId())
                .setPlatform(AiPlatformEnum.DEEPSEEK.getPlatform());

        // 调用
        AiPlatformEnum platform = modelService.validateReasoningPlatform(model);
        // 断言：不查 API 密钥
        assertEquals(AiPlatformEnum.DEEPSEEK, platform);
        verify(modelProviderService, never()).validateModelProvider(any());
    }

    @Test
    public void testValidateReasoningPlatform_mismatch() {
        // 准备参数：库里已有的不一致数据
        AiModelDO model = new AiModelDO().setId(randomLongId()).setProviderId(randomLongId())
                .setPlatform(AiPlatformEnum.DEEPSEEK.getPlatform())
                .setReasoningConfig(buildReasoningConfig());
        // mock 方法（modelProviderService）
        mockProvider(model.getProviderId(), AiPlatformEnum.ZHIPU);

        // 调用，并断言异常
        assertServiceException(() -> modelService.validateReasoningPlatform(model), MODEL_REASONING_PLATFORM_MISMATCH,
                AiPlatformEnum.DEEPSEEK.getPlatform(), AiPlatformEnum.ZHIPU.getPlatform());
    }

    // ========== 查询模型 ==========

    @Test
    @SuppressWarnings("unchecked")
    public void testGetModelPage_providerId() {
        // mock 方法：Mapper 的默认方法执行真实逻辑，便于断言最终的查询条件
        when(modelMapper.selectPage(any(AiModelPageReqVO.class))).thenCallRealMethod();
        // 准备参数：左栏选中供应商，按供应商、类型分页
        AiModelPageReqVO reqVO = new AiModelPageReqVO();
        reqVO.setProviderId(1024L);
        reqVO.setType(AiModelTypeEnum.EMBEDDING.getType());

        // 调用
        modelService.getModelPage(reqVO);
        // 断言：分页统计与列表同一条件，只含选中供应商；同排序值按编号稳定排序
        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).selectPage(eq(reqVO), wrapperCaptor.capture());
        LambdaQueryWrapperX<AiModelDO> wrapper = (LambdaQueryWrapperX<AiModelDO>) wrapperCaptor.getValue();
        String sqlSegment = wrapper.getSqlSegment();
        assertTrue(sqlSegment.contains("provider_id ="));
        assertTrue(sqlSegment.contains("type ="));
        String orderBy = sqlSegment.substring(sqlSegment.indexOf("ORDER BY"));
        assertTrue(orderBy.indexOf("sort ASC") < orderBy.indexOf("id ASC"), sqlSegment);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(1024L));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(AiModelTypeEnum.EMBEDDING.getType()));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testGetModelPage_providerIdNull() {
        // mock 方法
        when(modelMapper.selectPage(any(AiModelPageReqVO.class))).thenCallRealMethod();

        // 调用：未选供应商时，不按供应商过滤
        AiModelPageReqVO reqVO = new AiModelPageReqVO();
        modelService.getModelPage(reqVO);
        // 断言
        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).selectPage(eq(reqVO), wrapperCaptor.capture());
        assertFalse(((LambdaQueryWrapperX<AiModelDO>) wrapperCaptor.getValue()).getSqlSegment().contains("provider_id"));
    }

    @Test
    public void testGetModelListByStatusAndType_typeNull() {
        // mock 方法：Mapper 的默认方法执行真实逻辑，便于断言最终的查询条件
        when(modelMapper.selectListByStatusAndType(any(), any(), any())).thenCallRealMethod();

        // 调用：类型为空，例如说短剧任务的模型筛选，同时包含绘画、视频模型
        modelService.getModelListByStatusAndType(CommonStatusEnum.ENABLE.getStatus(), null, null);
        // 断言：只按状态过滤，不过滤类型
        String sqlSegment = captureSelectListWrapper().getSqlSegment();
        assertTrue(sqlSegment.contains("status ="));
        assertFalse(sqlSegment.contains("type ="));
    }

    @Test
    public void testGetModelListByStatusAndType_type() {
        // mock 方法
        when(modelMapper.selectListByStatusAndType(any(), any(), any())).thenCallRealMethod();

        // 调用
        modelService.getModelListByStatusAndType(CommonStatusEnum.ENABLE.getStatus(),
                AiModelTypeEnum.IMAGE.getType(), null);
        // 断言：按类型过滤
        LambdaQueryWrapperX<AiModelDO> wrapper = captureSelectListWrapper();
        assertTrue(wrapper.getSqlSegment().contains("type ="));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(AiModelTypeEnum.IMAGE.getType()));
    }

    @Test
    public void testGetModelListByStatusAndType_filterDisabledProvider() {
        AiModelDO enabled = buildModel(11L, PROVIDER_ID);
        AiModelDO disabled = buildModel(12L, DISABLED_PROVIDER_ID);
        AiModelDO orphan = buildModel(13L, 99L);
        when(modelMapper.selectListByStatusAndType(1, null, null)).thenReturn(List.of(disabled, enabled, orphan));
        when(modelProviderService.getModelProviderList()).thenReturn(List.of(
                buildProvider(PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE),
                buildProvider(DISABLED_PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.DISABLE)));

        List<AiModelDO> list = modelService.getModelListByStatusAndType(1, null, null);
        assertEquals(1, list.size());
        assertSame(enabled, list.get(0));
    }

    @Test
    public void testGetRequiredDefaultModel_skipDisabledProvider() {
        AiModelDO enabled = buildModel(11L, PROVIDER_ID);
        AiModelDO disabled = buildModel(12L, DISABLED_PROVIDER_ID);
        when(modelMapper.selectListByStatusAndType(CommonStatusEnum.ENABLE.getStatus(), AiModelTypeEnum.CHAT.getType(), null))
                .thenReturn(List.of(disabled, enabled));
        when(modelProviderService.getModelProviderList()).thenReturn(List.of(
                buildProvider(PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE),
                buildProvider(DISABLED_PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.DISABLE)));

        assertSame(enabled, modelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType()));
    }

    @Test
    public void testGetRequiredDefaultModel_onlyDisabledProvider() {
        when(modelMapper.selectListByStatusAndType(CommonStatusEnum.ENABLE.getStatus(), AiModelTypeEnum.CHAT.getType(), null))
                .thenReturn(List.of(buildModel(12L, DISABLED_PROVIDER_ID)));
        when(modelProviderService.getModelProviderList()).thenReturn(List.of(
                buildProvider(DISABLED_PROVIDER_ID, AiPlatformEnum.OPENAI, CommonStatusEnum.DISABLE)));

        assertServiceException(() -> modelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType()),
                MODEL_DEFAULT_NOT_EXISTS);
    }

    // ========== 对话模型 ==========

    @Test
    public void testGetChatModel_providerDisable() {
        mockModel(AiModelTypeEnum.CHAT);
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenThrow(
                exception(MODEL_PROVIDER_DISABLE));

        // 调用，并断言异常：供应商停用时不创建模型
        assertServiceException(() -> modelService.getChatModel(MODEL_ID), MODEL_PROVIDER_DISABLE);
        // 断言
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetChatModel_routeByProvider() {
        mockModel(AiModelTypeEnum.CHAT);
        AiModelProviderDO provider = new AiModelProviderDO().setId(PROVIDER_ID).setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setApiKey("sk-test").setUrl("https://api.example.com/v1");
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(provider);

        // 调用
        modelService.getChatModel(MODEL_ID);
        // 断言：按供应商的平台、密钥、地址路由
        verify(modelFactory).getOrCreateChatModel(AiPlatformEnum.OPENAI, "sk-test", "https://api.example.com/v1",
                null, null);
    }

    @Test
    public void testGetChatModel_noSession() {
        // mock 数据
        Long id = randomLongId();
        Long providerId = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setProviderId(providerId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // mock 方法（modelProviderService）
        AiModelProviderDO provider = mockProvider(providerId, AiPlatformEnum.DEEPSEEK);

        // 调用
        modelService.getChatModel(id, null);
        // 断言：按平台、API KEY、URL 交给工厂缓存；供应商 Header 一并传入，没有会话编号
        verify(modelFactory).getOrCreateChatModel(eq(AiPlatformEnum.DEEPSEEK), eq(provider.getApiKey()), eq(provider.getUrl()),
                same(provider.getHeaders()), isNull());
    }

    @Test
    public void testGetChatModel_withSession() {
        // mock 数据
        Long id = randomLongId();
        Long providerId = randomLongId();
        when(modelMapper.selectById(eq(id))).thenReturn(new AiModelDO().setId(id).setProviderId(providerId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        // mock 方法（modelProviderService）
        AiModelProviderDO provider = mockProvider(providerId, AiPlatformEnum.OPENAI);

        // 调用
        modelService.getChatModel(id, 42L);
        // 断言：供应商 Header、会话编号传给工厂，由工厂替换 {session} 占位符
        verify(modelFactory).getOrCreateChatModel(eq(AiPlatformEnum.OPENAI), eq(provider.getApiKey()), eq(provider.getUrl()),
                same(provider.getHeaders()), eq(42L));
    }

    // ========== 向量模型 ==========

    @Test
    public void testGetOrCreateVectorStore_chatModelRejected() {
        // 对话模型不能当向量模型使用
        when(modelMapper.selectById(11L)).thenReturn(buildModel(11L, PROVIDER_ID));
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));

        assertServiceException(() -> modelService.getOrCreateVectorStore(11L, Map.of()), MODEL_USE_TYPE_ERROR);
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetOrCreateVectorStore_embeddingModelAllowed() {
        AiModelDO embedding = buildModel(11L, PROVIDER_ID).setType(AiModelTypeEnum.EMBEDDING.getType());
        when(modelMapper.selectById(11L)).thenReturn(embedding);
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(buildProvider(PROVIDER_ID,
                AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE));

        modelService.getOrCreateVectorStore(11L, Map.of());

        verify(modelFactory).getOrCreateEmbeddingModel(any(), any(), any(), any(), eq("m11"));
    }

    // ========== 绘图模型 ==========

    @Test
    public void testGetImageModel_success() {
        // mock 数据：Stability AI 模型与密钥
        mockModelAndProvider(AiPlatformEnum.STABILITYAI, "stable-diffusion-xl-1024-v1-0", AiModelTypeEnum.IMAGE, AiPlatformEnum.STABILITYAI);
        ImageModel imageModel = mock(ImageModel.class);
        when(modelFactory.getOrCreateImageModel(AiPlatformEnum.STABILITYAI, API_KEY, URL,
                "stable-diffusion-xl-1024-v1-0")).thenReturn(imageModel);

        // 调用
        ImageModel result = modelService.getImageModel(MODEL_ID);
        // 断言：使用模型标识创建客户端
        assertSame(imageModel, result);
    }

    @Test
    public void testGetImageModel_platformMismatch() {
        // mock 数据：模型的平台为 OpenAI，API 密钥的平台为硅基流动
        mockModelAndProvider(AiPlatformEnum.OPENAI, "gpt-image-1", AiModelTypeEnum.IMAGE, AiPlatformEnum.SILICONFLOW);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getImageModel(MODEL_ID), IMAGE_MODEL_PLATFORM_MISMATCH,
                AiPlatformEnum.OPENAI.getPlatform(), AiPlatformEnum.SILICONFLOW.getPlatform());
        // 断言：不创建客户端
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetMidjourneyApi_success() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.MIDJOURNEY, "midjourney", AiModelTypeEnum.IMAGE, AiPlatformEnum.MIDJOURNEY);
        MidjourneyApi midjourneyApi = mock(MidjourneyApi.class);
        when(modelFactory.getOrCreateMidjourneyApi(API_KEY, URL)).thenReturn(midjourneyApi);

        // 调用
        MidjourneyApi result = modelService.getMidjourneyApi(MODEL_ID);
        // 断言
        assertSame(midjourneyApi, result);
    }

    @Test
    public void testGetMidjourneyApi_platformMismatch() {
        // mock 数据：模型的平台为 Midjourney，API 密钥的平台为 OpenAI
        mockModelAndProvider(AiPlatformEnum.MIDJOURNEY, "midjourney", AiModelTypeEnum.IMAGE, AiPlatformEnum.OPENAI);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getMidjourneyApi(MODEL_ID), IMAGE_MODEL_PLATFORM_MISMATCH,
                AiPlatformEnum.MIDJOURNEY.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        // 断言：不创建客户端
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetMidjourneyApiByApiKey_success() {
        // 准备参数：绘图记录绑定的 Midjourney 密钥
        AiModelProviderDO provider = new AiModelProviderDO().setId(PROVIDER_ID).setPlatform(AiPlatformEnum.MIDJOURNEY.getPlatform())
                .setApiKey(API_KEY).setUrl(URL);
        // mock 方法
        MidjourneyApi midjourneyApi = mock(MidjourneyApi.class);
        when(modelFactory.getOrCreateMidjourneyApi(API_KEY, URL)).thenReturn(midjourneyApi);

        // 调用
        MidjourneyApi result = modelService.getMidjourneyApi(provider);
        // 断言
        assertSame(midjourneyApi, result);
    }

    @Test
    public void testGetMidjourneyApiByApiKey_platformMismatch() {
        // 准备参数：绑定的密钥后来被改成了 OpenAI
        AiModelProviderDO provider = new AiModelProviderDO().setId(PROVIDER_ID).setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setApiKey(API_KEY).setUrl(URL);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getMidjourneyApi(provider), IMAGE_MODEL_PLATFORM_MISMATCH,
                AiPlatformEnum.MIDJOURNEY.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        // 断言：不创建客户端
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetArkService_success() {
        // mock 数据：豆包 Seedream 模型与密钥
        mockModelAndProvider(AiPlatformEnum.BYTEDANCE, "doubao-seedream-4-5-251128", AiModelTypeEnum.IMAGE, AiPlatformEnum.BYTEDANCE);
        ArkService arkService = mock(ArkService.class);
        when(modelFactory.getOrCreateArkService(API_KEY, URL)).thenReturn(arkService);

        // 调用
        ArkService result = modelService.getArkService(MODEL_ID);
        // 断言
        assertSame(arkService, result);
    }

    @Test
    public void testGetArkService_platformMismatch() {
        // mock 数据：模型的平台为豆包，API 密钥的平台为 OpenAI
        mockModelAndProvider(AiPlatformEnum.BYTEDANCE, "doubao-seedream-4-5-251128", AiModelTypeEnum.IMAGE, AiPlatformEnum.OPENAI);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getArkService(MODEL_ID), IMAGE_MODEL_PLATFORM_MISMATCH,
                AiPlatformEnum.BYTEDANCE.getPlatform(), AiPlatformEnum.OPENAI.getPlatform());
        // 断言：不创建客户端
        verifyNoInteractions(modelFactory);
    }

    // ========== 文字识别模型 ==========

    @Test
    public void testGetOcrModel_success() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.TENCENT, "GeneralAccurateOCR", AiModelTypeEnum.OCR, AiPlatformEnum.TENCENT);
        // mock 方法
        OcrModel ocrModel = mock(OcrModel.class);
        when(modelFactory.getOrCreateOcrModel(AiPlatformEnum.TENCENT, API_KEY, URL, "GeneralAccurateOCR"))
                .thenReturn(ocrModel);

        // 调用
        OcrModel result = modelService.getOcrModel(MODEL_ID);
        // 断言
        assertSame(ocrModel, result);
        // 断言：获取时不写库
        verify(modelMapper, never()).updateForSave(any(AiModelDO.class));
    }

    @Test
    public void testGetOcrModel_typeError() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.ALIBABA, "qwen-plus", AiModelTypeEnum.CHAT, AiPlatformEnum.ALIBABA);

        // 调用，并断言异常：不创建 OcrModel
        assertServiceException(() -> modelService.getOcrModel(MODEL_ID), MODEL_USE_TYPE_ERROR);
        // 断言
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetOcrModel_platformMismatch() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.TENCENT, "GeneralAccurateOCR", AiModelTypeEnum.OCR, AiPlatformEnum.BAIDU);

        // 调用，并断言异常：不创建 OcrModel
        assertServiceException(() -> modelService.getOcrModel(MODEL_ID), OCR_MODEL_PLATFORM_MISMATCH,
                AiPlatformEnum.TENCENT.getPlatform(), AiPlatformEnum.BAIDU.getPlatform());
        // 断言
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetOcrModel_platformNotSupported() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.OPENAI, "gpt-4o", AiModelTypeEnum.OCR, AiPlatformEnum.OPENAI);
        // mock 方法：平台是否支持文字识别，由工厂决定
        when(modelFactory.getOrCreateOcrModel(AiPlatformEnum.OPENAI, API_KEY, URL, "gpt-4o"))
                .thenThrow(exception(OCR_MODEL_PLATFORM_NOT_SUPPORTED, AiPlatformEnum.OPENAI.getPlatform()));

        // 调用，并断言异常：原样抛出工厂的业务异常
        assertServiceException(() -> modelService.getOcrModel(MODEL_ID), OCR_MODEL_PLATFORM_NOT_SUPPORTED,
                AiPlatformEnum.OPENAI.getPlatform());
    }

    @Test
    public void testGetOcrModel_configInvalid() {
        // mock 数据
        mockModelAndProvider(AiPlatformEnum.TENCENT, "NotExistsOCR", AiModelTypeEnum.OCR, AiPlatformEnum.TENCENT);
        OcrException ex = new OcrException("TENCENT", OcrException.Type.INVALID_CONFIG, "不支持的服务代码：NotExistsOCR");
        // mock 方法：工厂构造时校验失败
        when(modelFactory.getOrCreateOcrModel(AiPlatformEnum.TENCENT, API_KEY, URL, "NotExistsOCR")).thenThrow(ex);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getOcrModel(MODEL_ID), OCR_CONFIG_INVALID, ex.getMessage());
    }

    @Test
    public void testGetOcrModel_modelDisabled() {
        // mock 数据：模型禁用
        when(modelMapper.selectById(MODEL_ID)).thenReturn(new AiModelDO().setId(MODEL_ID).setProviderId(PROVIDER_ID)
                .setType(AiModelTypeEnum.OCR.getType()).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：不查密钥、不创建 OcrModel
        assertServiceException(() -> modelService.getOcrModel(MODEL_ID), MODEL_DISABLE);
        // 断言
        verifyNoInteractions(modelProviderService, modelFactory);
    }

    @Test
    public void testGetOcrModelList() {
        // mock 数据：可用、密钥禁用、平台不一致、平台暂不支持（不按平台名单筛选）、密钥不存在
        AiModelDO ok = buildOcrModel(10L, 100L, AiPlatformEnum.BAIDU);
        AiModelDO keyDisabled = buildOcrModel(11L, 101L, AiPlatformEnum.TENCENT);
        AiModelDO mismatch = buildOcrModel(12L, 102L, AiPlatformEnum.BYTEDANCE);
        AiModelDO reserved = buildOcrModel(13L, 103L, AiPlatformEnum.OPENAI);
        AiModelDO keyNotExists = buildOcrModel(14L, 999L, AiPlatformEnum.ALIBABA);
        when(modelMapper.selectListByStatusAndType(CommonStatusEnum.ENABLE.getStatus(), AiModelTypeEnum.OCR.getType(), null))
                .thenReturn(Arrays.asList(ok, keyDisabled, mismatch, reserved, keyNotExists));
        when(modelProviderService.getModelProviderList()).thenReturn(Arrays.asList(
                buildProvider(100L, AiPlatformEnum.BAIDU, CommonStatusEnum.ENABLE),
                buildProvider(101L, AiPlatformEnum.TENCENT, CommonStatusEnum.DISABLE),
                buildProvider(102L, AiPlatformEnum.TENCENT, CommonStatusEnum.ENABLE),
                buildProvider(103L, AiPlatformEnum.OPENAI, CommonStatusEnum.ENABLE)));

        // 调用
        List<AiModelDO> list = modelService.getOcrModelList();
        // 断言：按启用状态、平台一致过滤，不按平台名单二次筛选，也不创建 OcrModel
        assertEquals(Arrays.asList(ok, reserved), list);
        verifyNoInteractions(modelFactory);
    }

    // ========== 语音合成模型 ==========

    @Test
    public void testGetTextToSpeechModel_success() {
        // 准备参数
        AiModelProviderDO provider = randomPojo(AiModelProviderDO.class, o -> o.setPlatform(AiPlatformEnum.MINIMAX.getPlatform()));
        // mock 方法（modelFactory）
        AiSpeechModel speechModel = mock(AiSpeechModel.class);
        when(modelFactory.getOrCreateTextToSpeechModel(eq(AiPlatformEnum.MINIMAX), eq(provider.getApiKey()),
                eq(provider.getUrl()), eq("speech-2.8-hd"))).thenReturn(speechModel);

        // 调用
        AiSpeechModel result = modelService.getTextToSpeechModel(provider, "speech-2.8-hd");
        // 断言：按密钥的平台、地址创建，模型标识绑定在返回的对象上
        assertSame(speechModel, result);
    }

    @Test
    public void testGetTextToSpeechModel_platformInvalid() {
        // 准备参数
        AiModelProviderDO provider = randomPojo(AiModelProviderDO.class, o -> o.setPlatform("unknown"));

        // 调用，并断言异常：平台不存在时，不创建客户端
        assertThrows(IllegalArgumentException.class, () -> modelService.getTextToSpeechModel(provider, "tts"));
        // 断言
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testGetTencentTtsApi() {
        // 准备参数
        AiModelProviderDO provider = randomPojo(AiModelProviderDO.class, o -> o.setPlatform(AiPlatformEnum.TENCENT.getPlatform()));
        // mock 方法（modelFactory）
        TencentTtsApi tencentTtsApi = mock(TencentTtsApi.class);
        when(modelFactory.getOrCreateTencentTtsApi(eq(provider.getApiKey()), eq(provider.getUrl()))).thenReturn(tencentTtsApi);

        // 调用
        TencentTtsApi result = modelService.getTencentTtsApi(provider);
        // 断言
        assertSame(tencentTtsApi, result);
    }

    // ========== 测试模型 ==========

    @Test
    public void testTestModel_chat() {
        // mock 数据
        mockModelAndProvider(AiModelTypeEnum.CHAT);
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("pong")))));
        when(modelFactory.getOrCreateChatModel(eq(AiPlatformEnum.OPENAI), eq(API_KEY), anyString(), any(), isNull()))
                .thenReturn(chatModel);

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言
        assertTrue(respVO.getSuccess(), respVO.getMessage());
        assertEquals(AiModelTypeEnum.CHAT.getType(), respVO.getType());
        assertNotNull(respVO.getElapsedMs());
    }

    @Test
    public void testTestModel_chatFailMasksApiKey() {
        // mock 数据：异常消息带密钥
        mockModelAndProvider(AiModelTypeEnum.CHAT);
        when(modelFactory.getOrCreateChatModel(any(), anyString(), anyString(), any(), any()))
                .thenThrow(new IllegalStateException("401 Unauthorized, key=" + API_KEY));

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言：不抛异常，根因脱敏
        assertFalse(respVO.getSuccess());
        assertFalse(respVO.getMessage().contains(API_KEY));
        assertTrue(respVO.getMessage().contains("401 Unauthorized"));
    }

    @Test
    public void testTestModel_embedding() {
        // mock 数据
        mockModelAndProvider(AiModelTypeEnum.EMBEDDING);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(anyString())).thenReturn(new float[1024]);
        when(modelFactory.getOrCreateEmbeddingModel(eq(AiPlatformEnum.OPENAI), eq(API_KEY), anyString(), any(), anyString()))
                .thenReturn(embeddingModel);

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言：回显实际输出的向量维度
        assertTrue(respVO.getSuccess());
        assertEquals(1024, respVO.getDimension());
    }

    @Test
    public void testTestModel_rerank() {
        // mock 数据：重排成功
        AiModelProviderDO provider = mockModelAndProviderReturn(AiModelTypeEnum.RERANK);
        RerankModel rerankModel = mock(RerankModel.class);
        when(modelFactory.getOrCreateRerankModel(eq(AiPlatformEnum.OPENAI), eq(provider.getApiKey()), eq(provider.getUrl()),
                eq(provider.getHeaders()), eq("test-model"))).thenReturn(rerankModel);
        doReturn(new RerankResponse(List.of(
                DocumentWithScore.builder().withDocument(new Document("甲")).withScore(0.9D).build(),
                DocumentWithScore.builder().withDocument(new Document("乙")).withScore(0.1D).build())))
                .when(rerankModel).call(any(RerankRequest.class));

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言
        assertTrue(respVO.getSuccess());
        assertEquals("重排正常，返回 2 条", respVO.getMessage());

        // mock 数据：调用失败，重排模型抛出的脱敏消息作为失败根因
        doThrow(new AiRerankException("重排服务返回 HTTP 401")).when(rerankModel).call(any(RerankRequest.class));

        // 调用
        respVO = modelService.testModel(MODEL_ID);
        // 断言
        assertFalse(respVO.getSuccess());
        assertEquals("重排服务返回 HTTP 401", respVO.getMessage());

        // mock 数据：调用成功但没有结果
        doReturn(new RerankResponse(Collections.emptyList())).when(rerankModel).call(any(RerankRequest.class));

        // 调用
        respVO = modelService.testModel(MODEL_ID);
        // 断言
        assertFalse(respVO.getSuccess());
        assertEquals("重排服务没有返回结果", respVO.getMessage());
    }

    @Test
    public void testGetRerankModel() {
        // mock 数据：重排模型
        AiModelProviderDO provider = mockModelAndProviderReturn(AiModelTypeEnum.RERANK);
        RerankModel rerankModel = mock(RerankModel.class);
        when(modelFactory.getOrCreateRerankModel(eq(AiPlatformEnum.OPENAI), eq(provider.getApiKey()), eq(provider.getUrl()),
                eq(provider.getHeaders()), eq("test-model"))).thenReturn(rerankModel);

        // 调用
        RerankModel result = modelService.getRerankModel(MODEL_ID);
        // 断言
        assertSame(rerankModel, result);

        // mock 数据：不是重排模型
        mockModelAndProvider(AiModelTypeEnum.CHAT);

        // 调用，并断言异常
        assertServiceException(() -> modelService.getRerankModel(MODEL_ID), MODEL_USE_TYPE_ERROR);
    }

    @Test
    public void testTestModel_unsupportedType() {
        // mock 数据
        mockModelAndProvider(AiModelTypeEnum.IMAGE);

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言：不发起调用
        assertFalse(respVO.getSuccess());
        verifyNoInteractions(modelFactory);
    }

    @Test
    public void testTestModel_notExists() {
        assertServiceException(() -> modelService.testModel(MODEL_ID), MODEL_NOT_EXISTS);
        verifyNoInteractions(modelProviderService, modelFactory);
    }

    // ========== 测试能力提示 ==========

    @Test
    public void testGetModelCapabilityHintList() {
        // 调用
        List<AiModelCapabilityHintRespVO> list = modelService.getModelCapabilityHintList();
        // 断言：Spring AI 只有 Ollama 图片输入一项（一级），不查库、不建模型
        assertEquals(1, list.size());
        AiModelCapabilityHintRespVO hint = list.get(0);
        assertEquals(AiPlatformEnum.OLLAMA.getPlatform(), hint.getPlatform());
        assertEquals(1, hint.getLevel());
        assertEquals(AiModelCapabilityEnum.IMAGE_INPUT.getFeature(), hint.getFeature());
        assertTrue(hint.getMessage().contains("Base64"), hint.getMessage());
        verifyNoInteractions(modelMapper, modelProviderService, modelFactory);
    }

    // ========== 测试数据 ==========

    private void mockUpdateForSaveCallRealMethod() {
        // updateForSave 是 Mapper 的默认方法，执行真实逻辑，便于断言最终的 update(entity, wrapper)
        doCallRealMethod().when(modelMapper).updateForSave(any(AiModelDO.class));
    }

    private AiModelDO mockModel(AiModelTypeEnum type) {
        AiModelDO model = buildModel(type);
        when(modelMapper.selectById(MODEL_ID)).thenReturn(model);
        return model;
    }

    private void mockModelAndProvider(AiModelTypeEnum type) {
        mockModelAndProvider(AiPlatformEnum.OPENAI, "test-model", type, AiPlatformEnum.OPENAI);
    }

    private AiModelProviderDO mockModelAndProviderReturn(AiModelTypeEnum type) {
        mockModelAndProvider(type);
        return modelProviderService.validateModelProvider(PROVIDER_ID);
    }

    private void mockModelAndProvider(AiPlatformEnum modelPlatform, String model, AiModelTypeEnum type,
                                      AiPlatformEnum providerPlatform) {
        when(modelMapper.selectById(MODEL_ID)).thenReturn(new AiModelDO().setId(MODEL_ID).setProviderId(PROVIDER_ID)
                .setPlatform(modelPlatform.getPlatform()).setModel(model)
                .setType(type.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        mockProvider(PROVIDER_ID, providerPlatform);
    }

    private AiModelProviderDO mockProvider(Long providerId, AiPlatformEnum platform) {
        AiModelProviderDO provider = buildProvider(providerId, platform, CommonStatusEnum.ENABLE)
                .setHeaders(Map.of("X-Session", "{session}"));
        when(modelProviderService.validateModelProvider(eq(providerId))).thenReturn(provider);
        return provider;
    }

    private AiModelDO captureInsert() {
        ArgumentCaptor<AiModelDO> captor = ArgumentCaptor.forClass(AiModelDO.class);
        verify(modelMapper).insert(captor.capture());
        return captor.getValue();
    }

    @SuppressWarnings("unchecked")
    private LambdaQueryWrapperX<AiModelDO> captureSelectListWrapper() {
        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).selectList(wrapperCaptor.capture());
        return (LambdaQueryWrapperX<AiModelDO>) wrapperCaptor.getValue();
    }

    /**
     * 断言 updateForSave 恰好执行一次，最终只有一条 update(entity, wrapper)
     *
     * @param clearCount wrapper 中置空思考配置的次数
     * @return 更新的实体
     */
    @SuppressWarnings("unchecked")
    private AiModelDO assertUpdateForSave(int clearCount) {
        verify(modelMapper).updateForSave(any(AiModelDO.class));
        ArgumentCaptor<AiModelDO> entityCaptor = ArgumentCaptor.forClass(AiModelDO.class);
        ArgumentCaptor<Wrapper<AiModelDO>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(modelMapper).update(entityCaptor.capture(), wrapperCaptor.capture());
        verify(modelMapper, never()).updateById(any(AiModelDO.class));
        String sqlSet = ((LambdaUpdateWrapper<AiModelDO>) wrapperCaptor.getValue()).getSqlSet();
        assertEquals(clearCount, countOf(StrUtil.nullToEmpty(sqlSet), "reasoning_config="), sqlSet);
        // 置空时显式声明 jdbcType，避免 Oracle、达梦等数据库不支持 OTHER
        // （其他可空字段为 null 时同样置空，也使用 VARCHAR / INTEGER / DOUBLE，所以这里只要求不少于思考配置的次数）
        assertTrue(countOf(StrUtil.nullToEmpty(sqlSet), BaseMapperX.JDBC_TYPE_VARCHAR) >= clearCount, sqlSet);
        return entityCaptor.getValue();
    }

    private static int countOf(String text, String token) {
        int count = 0;
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + token.length())) {
            count++;
        }
        return count;
    }

    private static void assertReasoningInvalid(AiModelSaveReqVO.ReasoningConfig config, String message) {
        AiModelSaveReqVO reqVO = buildSaveReqVO(null).setReasoningConfig(config);
        ConstraintViolationException e = assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(reqVO));
        boolean matched = false;
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            matched = matched || message.equals(violation.getMessage());
        }
        assertTrue(matched, e.getMessage());
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new HashSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static List<String> levelNames(AiModelDO.ReasoningConfig config) {
        List<String> names = new ArrayList<>();
        for (AiModelDO.ReasoningLevel level : config.getLevels()) {
            names.add(level.getLevel());
        }
        return names;
    }

    private static AiModelDO buildModel(AiModelTypeEnum type) {
        return new AiModelDO().setId(MODEL_ID).setProviderId(PROVIDER_ID).setType(type.getType())
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("gpt-4o").setName("GPT")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private static AiModelDO buildModel(Long id, Long providerId) {
        return new AiModelDO().setId(id).setProviderId(providerId).setType(AiModelTypeEnum.CHAT.getType())
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("m" + id).setName("M" + id)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private static AiModelDO buildOcrModel(Long id, Long providerId, AiPlatformEnum platform) {
        return new AiModelDO().setId(id).setProviderId(providerId).setPlatform(platform.getPlatform())
                .setType(AiModelTypeEnum.OCR.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private static AiModelProviderDO buildProvider(Long id, AiPlatformEnum platform, CommonStatusEnum status) {
        return new AiModelProviderDO().setId(id).setPlatform(platform.getPlatform()).setApiKey(API_KEY).setUrl(URL)
                .setStatus(status.getStatus());
    }

    private static AiModelDO buildConfiguredModel(Long id) {
        AiModelSaveReqVO reqVO = buildConfiguredReqVO(id);
        return new AiModelDO().setId(id).setProviderId(reqVO.getProviderId()).setPlatform(reqVO.getPlatform())
                .setType(reqVO.getType()).setReasoningConfig(buildReasoningConfig());
    }

    private static AiModelSaveReqVO buildConfiguredReqVO(Long id) {
        return buildSaveReqVO(id).setReasoningConfig(buildReasoningConfigReqVO());
    }

    private static AiModelDO.ReasoningConfig buildReasoningConfig() {
        List<AiModelDO.ReasoningLevel> levels = new ArrayList<>();
        levels.add(new AiModelDO.ReasoningLevel("off", Map.of("thinking", Map.of("type", "disabled"))));
        levels.add(new AiModelDO.ReasoningLevel("high",
                Map.of("thinking", Map.of("type", "enabled"), "reasoning_effort", "high")));
        return new AiModelDO.ReasoningConfig(levels, "high");
    }

    private static AiModelSaveReqVO.ReasoningConfig buildReasoningConfigReqVO() {
        return buildReasoningConfigReqVO("high",
                buildReasoningLevelReqVO("off", Map.of("thinking", Map.of("type", "disabled"))),
                buildReasoningLevelReqVO("high", Map.of("thinking", Map.of("type", "enabled"), "reasoning_effort", "high")));
    }

    private static AiModelSaveReqVO.ReasoningConfig buildReasoningConfigReqVO(String defaultLevel,
                                                                              AiModelSaveReqVO.ReasoningLevel... levels) {
        return new AiModelSaveReqVO.ReasoningConfig().setLevels(new ArrayList<>(Arrays.asList(levels)))
                .setDefaultLevel(defaultLevel);
    }

    private static AiModelSaveReqVO.ReasoningLevel buildReasoningLevelReqVO(String level) {
        return buildReasoningLevelReqVO(level, new LinkedHashMap<>());
    }

    private static AiModelSaveReqVO.ReasoningLevel buildReasoningLevelReqVO(String level, Map<String, Object> options) {
        return new AiModelSaveReqVO.ReasoningLevel().setLevel(level).setOptions(options);
    }

    private static AiModelSaveReqVO.ReasoningConfig buildEmptyReasoningConfig() {
        return new AiModelSaveReqVO.ReasoningConfig().setLevels(new ArrayList<>());
    }

    private static AiModelSaveReqVO buildSaveReqVO(Long id) {
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setId(id);
        reqVO.setProviderId(100L); // 固定：更新时模型的供应商不能变更，库里的模型与请求须一致
        reqVO.setName("DeepSeek 对话");
        reqVO.setModel("deepseek-chat");
        reqVO.setPlatform(AiPlatformEnum.DEEPSEEK.getPlatform());
        reqVO.setType(AiModelTypeEnum.CHAT.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        // 对话模型必填：输出上限、输入上限
        reqVO.setMaxOutputTokens(4096);
        reqVO.setContextTokens(64096);
        return reqVO;
    }

    private static AiModelSaveReqVO buildUpdateReqVO(Long providerId, AiModelTypeEnum type) {
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setId(MODEL_ID);
        reqVO.setProviderId(providerId);
        reqVO.setName("GPT");
        reqVO.setModel("gpt-4o");
        reqVO.setPlatform(AiPlatformEnum.OPENAI.getPlatform());
        reqVO.setType(type.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        if (type == AiModelTypeEnum.CHAT) {
            reqVO.setMaxOutputTokens(4096);
            reqVO.setContextTokens(64096);
        }
        return reqVO;
    }

    private static AiModelSaveReqVO buildPlatformSaveReqVO(AiPlatformEnum platform) {
        AiModelSaveReqVO reqVO = new AiModelSaveReqVO();
        reqVO.setProviderId(PROVIDER_ID);
        reqVO.setName("GPT");
        reqVO.setModel("gpt-4o");
        reqVO.setPlatform(platform.getPlatform());
        reqVO.setType(AiModelTypeEnum.CHAT.getType());
        reqVO.setSort(1);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setMaxOutputTokens(4096);
        reqVO.setContextTokens(64096);
        return reqVO;
    }

}
