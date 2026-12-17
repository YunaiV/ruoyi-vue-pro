package cn.iocoder.yudao.module.ai1.service.memory;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_TYPE_NOT_CHAT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * {@link AiMemoryTool} 的单元测试
 *
 * @author 芋道源码
 */
public class AiMemoryToolTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiMemoryTool memoryTool;

    @Mock
    private AiAgentMemoryService memoryService;
    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;
    @Mock
    private StreamingChatModel chatModel;

    @Test
    public void testLoadMemory() {
        // mock 方法
        when(memoryService.getMemoryByAgentIdAndUserId(1L, 100L))
                .thenReturn(AiAgentMemoryDO.builder().content("## 用户画像\n- 程序员").build());

        // 调用
        String result = memoryTool.loadMemory(1L, 100L);
        // 断言
        assertEquals("## 用户画像\n- 程序员", result);

        // 调用：编号为空
        String nullIdResult = memoryTool.loadMemory(null, 100L);
        // 断言：不查询
        assertNull(nullIdResult);
        verify(memoryService, never()).getMemoryByAgentIdAndUserId(isNull(), any());
    }

    @Test
    public void testMergePrompt() {
        // 按模板合入记忆
        assertEquals("你是客服\n\n以下是该用户的历史长期记忆（Markdown），请在回答时结合这些信息；"
                + "若与用户当前表述冲突，以当前表述为准：\n## 用户画像\n- 程序员",
                memoryTool.mergePrompt("你是客服", "  ## 用户画像\n- 程序员 \n"));
        // 记忆为空时原样返回
        assertEquals("你是客服", memoryTool.mergePrompt("你是客服", " "));
        assertEquals("", memoryTool.mergePrompt(null, null));
    }

    @Test
    public void testGenerate_modelNotChat() {
        // mock 方法
        when(modelService.validateChatModel(1L, 2L)).thenThrow(exception(MODEL_TYPE_NOT_CHAT));

        // 调用，并断言异常
        assertServiceException(() -> memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 2000), MODEL_TYPE_NOT_CHAT);
        // 断言
        verifyNoInteractions(requestLogService);
    }

    @Test
    public void testGenerate_prompt() {
        // mock 方法
        mockChat("## 用户画像\n- 程序员");
        // 准备参数：只取 text 分块，工具分块不进入归档
        AiSessionMessageDO.Part toolPart = AiSessionMessageDO.Part.builder().type("tool").text("工具调用不应出现").build();
        List<AiSessionMessageDO> messages = ImmutableList.of(
                new AiSessionMessageDO().setRole("user").setParts(AiSessionUtils.buildTextParts("我是程序员")),
                new AiSessionMessageDO().setRole("assistant").setParts(ImmutableList.of(toolPart,
                        AiSessionUtils.buildTextParts("好的").get(0))));

        // 调用
        String memory = memoryTool.generate(buildAgent(), 100L, " 旧记忆 ", messages, 500);
        // 断言
        assertEquals("## 用户画像\n- 程序员", memory);
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        List<ChatMessage> instructions = requestCaptor.getValue().messages();
        assertEquals(2, instructions.size());
        SystemMessage systemMessage = assertInstanceOf(SystemMessage.class, instructions.get(0));
        UserMessage userMessage = assertInstanceOf(UserMessage.class, instructions.get(1));
        assertTrue(systemMessage.text().endsWith("总长度不超过 500 字。"));
        assertEquals("【历史记忆】\n旧记忆\n\n【最新对话】\n用户：我是程序员\n助手：好的\n", userMessage.singleText());
        // 断言：单轮调用，不带工具
        assertTrue(CollUtil.isEmpty(requestCaptor.getValue().toolSpecifications()));
        // 断言：采集模型包装按轮次采集原生完整响应的用量
        verify(requestLogService).setCreateReqDTO(any(), any(ChatResponse.class), eq("round:1"));
        // 断言：写一行长期记忆请求日志，成功
        verify(requestLogService).createRequestLogAsync(argThatLog(AiRequestLogStatusEnum.SUCCESS));
    }

    @Test
    public void testGenerate_normalizeSections() {
        // mock 方法：标题与内容压成一行
        mockChat("##用户画像-后端工程师##偏好习惯-简洁回答");

        // 调用
        String result = memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 2000);
        // 断言
        assertEquals("## 用户画像\n- 后端工程师\n\n## 偏好习惯\n- 简洁回答", result);
    }

    @Test
    public void testGenerate_defaultMaxLength() {
        // mock 方法
        mockChat("用户喜欢😀表情");

        // 调用：未配置长度上限时使用默认值
        String memory = memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 0);
        // 断言
        assertEquals("用户喜欢😀表情", memory);
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        assertTrue(((SystemMessage) requestCaptor.getValue().messages().get(0)).text().endsWith("总长度不超过 2000 字。"));

        // 调用
        String result = memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 5);
        // 断言：按长度上限截断，不拆开代理对
        assertEquals("用户喜欢", result);
    }

    @Test
    public void testGenerate_empty() {
        // mock 方法
        mockChat("  ");

        // 调用
        boolean result = StrUtil.isBlank(memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 2000));
        // 断言：模型无输出时返回空，由调用方跳过写入
        assertTrue(result);
    }

    @Test
    public void testGenerate_modelFail() {
        // mock 方法：流式回调报错
        mockModel();
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onError(new IllegalStateException("模型超时"));
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

        // 调用，并断言异常：异常抛出，请求日志记为失败
        assertThrows(IllegalStateException.class, () -> memoryTool.generate(buildAgent(), 100L, null, ImmutableList.of(), 2000));
        // 断言
        verify(requestLogService).createRequestLogAsync(argThatLog(AiRequestLogStatusEnum.FAIL));
    }

    // ========== mock 方法 ==========

    private void mockModel() {
        AiModelDO model = new AiModelDO().setId(2L).setProviderId(1L).setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setModel("gpt-4o").setType(1);
        when(modelService.validateChatModel(1L, 2L)).thenReturn(model);
        when(modelService.getChatModel(2L)).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), eq(100L), eq(AiRequestLogBizTypeEnum.MEMORY), eq(1L), eq(model)))
                .thenReturn(new AiRequestLogCreateReqDTO());
    }

    private void mockChat(String content) {
        mockModel();
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(content)).build());
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
    }

    private static AiRequestLogCreateReqDTO argThatLog(AiRequestLogStatusEnum status) {
        return argThat(log -> status.getStatus().equals(log.getStatus())
                && Long.valueOf(1L).equals(log.getAgentId()));
    }

    // ========== 测试数据 ==========

    private static AiAgentDO buildAgent() {
        return new AiAgentDO().setId(1L).setProviderId(1L).setModelId(2L);
    }

}
