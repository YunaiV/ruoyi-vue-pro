package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.workspace.AiSessionWorkspaceRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMessageMapper;
import cn.iocoder.yudao.module.ai1.dal.redis.session.AiSessionWorkspaceLockRedisDAO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionNoticeStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxWorkspaceBO;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionEventManager;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisTimeoutException;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_MESSAGE_COMPACTING;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_SUB_AGENT_READ_ONLY;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionServiceImpl} 的单元测试：会话的增删改查，以及子会话创建、嵌套深度、后台结果通知与根会话自动续轮
 *
 * @author 芋道源码
 */
@Import({AiSessionServiceImpl.class, AiSessionMessageServiceImpl.class, AiSessionWorkspaceLockRedisDAO.class,
        YudaoAiProperties.class})
public class AiSessionServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long AGENT_ID = 1L;
    private static final Long CHILD_AGENT_ID = 2L;

    @Resource
    private AiSessionServiceImpl sessionService;

    @MockitoSpyBean
    private AiSessionMapper sessionMapper;
    @Resource
    private AiSessionMessageMapper sessionMessageMapper;
    @Resource
    private YudaoAiProperties aiProperties;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoSpyBean
    private AiSessionMessageService sessionMessageService;
    @MockitoBean
    private AiKnowledgeChunkService knowledgeChunkService;
    @MockitoBean
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @MockitoBean
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    @MockitoBean
    private AiSessionStreamRuntime sessionStreamRuntime;
    @MockitoBean
    private AiSessionEventManager sessionEventManager;
    @MockitoBean
    private AiSandboxInstanceService sandboxInstanceService;
    @MockitoBean
    private RedissonClient redissonClient;

    @Test
    public void testCreateSessionMy_success() {
        // 调用
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        // 断言
        AiSessionDO session = sessionMapper.selectById(id);
        assertEquals(100L, session.getUserId());
        assertEquals(1L, session.getAgentId());
        assertEquals(AiSessionDO.TITLE_DEFAULT, session.getTitle());
        assertFalse(session.getPinned());
        assertFalse(session.getWebSearch());
        assertNull(session.getReasoningLevel());
        verify(agentService).validateAgentUsable(1L, 100L);
    }

    @Test
    public void testCreateSessionMy_withSettings() {
        // 调用：一并保存新会话选择的模型、联网、思考档位
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L)
                .setModelId(9L).setWebSearch(true).setReasoningLevel("high"));
        // 断言
        AiSessionDO session = sessionMapper.selectById(id);
        assertEquals(9L, session.getModelId());
        assertTrue(session.getWebSearch());
        assertEquals("high", session.getReasoningLevel());
        verify(modelService).validateChatModel(null, 9L);
    }

    @Test
    public void testCreateSessionMy_agentNotUsable() {
        // mock 方法：Agent 不可用
        doThrow(exception(AGENT_NOT_EXISTS)).when(agentService).validateAgentUsable(eq(1L), eq(100L));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.createSessionMy(100L,
                new AiSessionCreateMyReqVO().setAgentId(1L)), AGENT_NOT_EXISTS);
        // 断言：不落库
        assertEquals(0, sessionMapper.selectCount());
    }

    @Test
    public void testUpdateSessionMy_success() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用：改标题并置顶
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setTitle("  改标题  ").setPinned(true));
        // 断言
        AiSessionDO session = sessionMapper.selectById(id);
        assertEquals("改标题", session.getTitle());
        assertTrue(session.getPinned());
        assertNotNull(session.getPinnedTime());

        // 调用：取消置顶，标题为空时不修改
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setTitle(" ").setPinned(false));
        // 断言
        session = sessionMapper.selectById(id);
        assertEquals("改标题", session.getTitle());
        assertFalse(session.getPinned());
        assertNull(session.getPinnedTime());
    }

    @Test
    public void testUpdateSessionMy_pinnedOnly() {
        // mock 数据：更新时间改为较早的时间
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        LocalDateTime oldTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        sessionMapper.update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .set(AiSessionDO::getUpdateTime, oldTime));

        // 调用：只置顶
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setPinned(true));
        // 断言：标题不变，置顶时间写入，更新时间自动填充
        AiSessionDO session = sessionMapper.selectById(id);
        assertEquals(AiSessionDO.TITLE_DEFAULT, session.getTitle());
        assertTrue(session.getPinned());
        assertNotNull(session.getPinnedTime());
        assertTrue(session.getUpdateTime().isAfter(oldTime));

        // 调用：只取消置顶
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setPinned(false));
        // 断言：置顶时间清空
        session = sessionMapper.selectById(id);
        assertEquals(AiSessionDO.TITLE_DEFAULT, session.getTitle());
        assertFalse(session.getPinned());
        assertNull(session.getPinnedTime());
    }

    @Test
    public void testUpdateSessionMy_titleOnly() {
        // mock 数据：已置顶
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setPinned(true));

        // 调用：只改标题
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setTitle("改标题"));
        // 断言：置顶、置顶时间不受影响
        AiSessionDO session = sessionMapper.selectById(id);
        assertEquals("改标题", session.getTitle());
        assertTrue(session.getPinned());
        assertNotNull(session.getPinnedTime());
    }

    @Test
    public void testUpdateSessionMy_settings() {
        // mock 数据：更新时间改为较早的时间
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        LocalDateTime oldTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        sessionMapper.update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .set(AiSessionDO::getUpdateTime, oldTime));

        // 调用：开启联网、选择思考档位；只改设置，不改变会话的活跃时间
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setWebSearch(true).setReasoningLevel("high"));
        AiSessionDO session = sessionService.getSession(id);
        assertTrue(session.getWebSearch());
        assertEquals("high", session.getReasoningLevel());
        assertEquals(oldTime, session.getUpdateTime());

        // 调用：只改标题，未提供的设置不修改
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setTitle("改标题"));
        session = sessionService.getSession(id);
        assertTrue(session.getWebSearch());
        assertEquals("high", session.getReasoningLevel());

        // 调用：思考档位传空串，恢复模型默认；联网不变
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setReasoningLevel(""));
        session = sessionService.getSession(id);
        assertTrue(session.getWebSearch());
        assertNull(session.getReasoningLevel());

        // 调用：切换模型时，思考档位恢复模型默认
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id).setWebSearch(false).setReasoningLevel("low"));
        sessionService.updateSessionModelMy(100L, new AiSessionUpdateModelReqVO().setId(id).setModelId(9L));
        session = sessionService.getSession(id);
        assertFalse(session.getWebSearch());
        assertNull(session.getReasoningLevel());
        assertEquals(9L, session.getModelId());
    }

    @Test
    public void testUpdateSessionMy_otherUser() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.updateSessionMy(200L,
                new AiSessionUpdateMyReqVO().setId(id).setTitle("改标题")), SESSION_NOT_EXISTS);
        // 断言
        assertEquals(AiSessionDO.TITLE_DEFAULT, sessionMapper.selectById(id).getTitle());
    }

    @Test
    public void testUpdateSessionModelMy_setAndClear() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用：改选模型
        sessionService.updateSessionModelMy(100L, new AiSessionUpdateModelReqVO().setId(id).setModelId(9L));
        // 断言
        assertEquals(9L, sessionMapper.selectById(id).getModelId());
        verify(modelService).validateChatModel(null, 9L);

        // 调用：置空，恢复 Agent 默认模型
        sessionService.updateSessionModelMy(100L, new AiSessionUpdateModelReqVO().setId(id).setModelId(null));
        // 断言
        assertNull(sessionMapper.selectById(id).getModelId());
        verify(modelService, times(1)).validateChatModel(any(), any());
    }

    @Test
    public void testUpdateSessionModelMy_otherUser() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.updateSessionModelMy(200L,
                new AiSessionUpdateModelReqVO().setId(id).setModelId(9L)), SESSION_NOT_EXISTS);
        // 断言
        assertNull(sessionMapper.selectById(id).getModelId());
        verifyNoInteractions(modelService);
    }

    @Test
    public void testDeleteSessionMy_otherUser() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.deleteSessionMy(200L, id), SESSION_NOT_EXISTS);
        // 断言
        assertNotNull(sessionMapper.selectById(id));
        verifyNoInteractions(sessionMessageService);
    }

    @Test
    public void testDeleteSessionMy_success() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 调用
        sessionService.deleteSessionMy(100L, id);
        // 断言
        assertNull(sessionMapper.selectById(id));
        // 删除前先取消仍在生成的回复
        verify(sessionMessageService).cancelSessionMessageGeneration(Collections.singletonList(id));
        verify(sessionMessageService).deleteSessionMessageListBySessionIds(Collections.singletonList(id));
    }

    @Test
    public void testDeleteSessionMy_compacting() {
        // mock 数据：正在整理上下文，取消生成被拒绝
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        doThrow(exception(SESSION_MESSAGE_COMPACTING)).when(sessionMessageService)
                .cancelSessionMessageGeneration(Collections.singletonList(id));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.deleteSessionMy(100L, id), SESSION_MESSAGE_COMPACTING);
        // 断言：停止意图没有落地，本次删除失败，会话与消息都保留，后台生成结束后可以重试
        assertNotNull(sessionMapper.selectById(id));
        verify(sessionMessageService, never()).deleteSessionMessageListBySessionIds(any());
    }

    @Test
    public void testDeleteSessionMy_subAgentTree() {
        // mock 数据：顶层会话 → 子 Agent 会话 → 孙 Agent 会话，另有一个无关会话
        Long rootId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long childId = insertSubAgentSession(100L, rootId);
        Long grandchildId = insertSubAgentSession(100L, childId);
        Long otherId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));

        // 子 Agent 会话不能单独删除
        assertServiceException(() -> sessionService.deleteSessionMy(100L, childId), SESSION_SUB_AGENT_READ_ONLY);
        assertNotNull(sessionMapper.selectById(childId));

        // 删除顶层会话：一并删除整棵子会话树，先上层后下层取消生成
        sessionService.deleteSessionMy(100L, rootId);
        List<Long> ids = Arrays.asList(rootId, childId, grandchildId);
        ids.forEach(id -> assertNull(sessionMapper.selectById(id)));
        assertNotNull(sessionMapper.selectById(otherId));
        verify(sessionMessageService).cancelSessionMessageGeneration(ids);
        verify(sessionMessageService).deleteSessionMessageListBySessionIds(ids);
    }

    @Test
    public void testDeleteSessionMy_subAgentTreeDeeperThanMaxDepth() {
        // mock 数据：顶层会话 → 子 → 孙 → 曾孙，最下层仍在生成；之后把最大嵌套深度调低到 1
        Long rootId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long childId = insertSubAgentSession(100L, rootId);
        Long grandchildId = insertSubAgentSession(100L, childId);
        Long leafId = insertSubAgentSession(100L, grandchildId);
        AiSessionMessageDO leafMessage = new AiSessionMessageDO().setSessionId(leafId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageMapper.insert(leafMessage);
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        aiProperties.getSession().getSubAgent().setMaxDepth(1);
        try {
            // 调用
            sessionService.deleteSessionMy(100L, rootId);
        } finally {
            aiProperties.getSession().getSubAgent().setMaxDepth(maxDepth);
        }
        // 断言：删除不受最大嵌套深度限制，调低前创建的更深子会话也先上层后下层取消、删除
        List<Long> ids = Arrays.asList(rootId, childId, grandchildId, leafId);
        ids.forEach(id -> assertNull(sessionMapper.selectById(id)));
        verify(sessionMessageService).cancelSessionMessageGeneration(ids);
        verify(sessionStreamRuntime).cancelMessage(leafMessage.getId(), false);
        verify(sessionMessageService).deleteSessionMessageListBySessionIds(ids);
        assertNull(sessionMessageMapper.selectById(leafMessage.getId()));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testDeleteSessionMy_lockSubAgentTree() throws Exception {
        // mock 数据：顶层会话 → 子 Agent 会话
        Long rootId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long childId = insertSubAgentSession(100L, rootId);
        // 删除读完会话树后暂停：此时子会话应已按当前读（FOR UPDATE）锁定，直到删除提交。
        // MySQL 可重复读下，快照读读不到等锁期间其他事务已提交的子会话；H2 的可重复读不复现这一点，这里验证逐层的行锁
        CountDownLatch treeLoaded = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            treeLoaded.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS));
            return null;
        }).when(sessionMessageService).cancelSessionMessageGeneration(any());
        CompletableFuture<Void> delete = CompletableFuture.runAsync(() -> sessionService.deleteSessionMy(100L, rootId));
        assertTrue(treeLoaded.await(10, TimeUnit.SECONDS));

        // 调用：其他事务锁定子会话（例如在它下面创建子会话），需等删除提交
        CompletableFuture<Integer> update = CompletableFuture.supplyAsync(() -> sessionMapper.updateForLockById(childId));
        Thread.sleep(300);
        assertFalse(update.isDone());
        release.countDown();
        delete.get(10, TimeUnit.SECONDS);
        // 断言：删除提交后才执行，子会话已随上层会话删除
        assertEquals(0, update.get(10, TimeUnit.SECONDS));
        assertNull(sessionMapper.selectById(rootId));
        assertNull(sessionMapper.selectById(childId));
        verify(sessionMessageService).deleteSessionMessageListBySessionIds(Arrays.asList(rootId, childId));
        // 断言：每一层都按当前读查询子会话，不使用快照读
        verify(sessionMapper).selectListForUpdate(any(SFunction.class), eq(Collections.singletonList(rootId)));
        verify(sessionMapper).selectListForUpdate(any(SFunction.class), eq(Collections.singletonList(childId)));
    }

    @Test
    public void testValidateSessionMy_subAgent() {
        // mock 数据：子 Agent 会话的归属沿上层链校验
        Long rootId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long childId = insertSubAgentSession(100L, rootId);
        Long grandchildId = insertSubAgentSession(100L, childId);

        // 本人：可以查看，但不可写
        assertEquals(grandchildId, sessionService.validateSessionMy(100L, grandchildId).getId());
        assertServiceException(() -> sessionService.validateSessionMyWritable(100L, grandchildId), SESSION_SUB_AGENT_READ_ONLY);
        assertEquals(rootId, sessionService.validateSessionMyWritable(100L, rootId).getId());
        // 他人：不存在
        assertServiceException(() -> sessionService.validateSessionMy(200L, grandchildId), SESSION_NOT_EXISTS);
        // 上层会话已删除：不存在
        sessionMapper.deleteById(rootId);
        assertServiceException(() -> sessionService.validateSessionMy(100L, grandchildId), SESSION_NOT_EXISTS);
    }

    @Test
    public void testGetSessionList_excludeSubAgent() {
        // mock 数据：子 Agent 会话不出现在会话列表、分页、使用用户中
        Long rootId = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        insertSubAgentSession(200L, rootId);

        assertEquals(Collections.singletonList(rootId),
                sessionService.getSessionListByUserId(100L, null).stream().map(AiSessionDO::getId).collect(Collectors.toList()));
        assertEquals(Collections.singletonList(rootId),
                sessionService.getSessionPage(new AiSessionPageReqVO()).getList().stream().map(AiSessionDO::getId).collect(Collectors.toList()));
        assertEquals(Collections.singletonList(100L), sessionService.getUserIdListByAgentId(1L));
    }

    private Long insertSubAgentSession(Long userId, Long parentSessionId) {
        AiSessionDO session = new AiSessionDO().setUserId(userId).setAgentId(1L).setTitle("子任务")
                .setPinned(false).setWebSearch(false).setParentSessionId(parentSessionId)
                .setParentMessageId(1L).setParentToolCallId("call_1");
        sessionMapper.insert(session);
        return session.getId();
    }

    // ========== 工作空间 ==========

    @Test
    public void testGetSessionWorkspaceMy_noWorkspace() {
        // mock 数据：智能体开启了代码沙箱，会话还没有使用过沙箱
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));
        when(agentService.getAgent(AGENT_ID)).thenReturn(new AiAgentDO().setId(AGENT_ID).setSandboxConfigId(1L));

        // 调用
        AiSessionWorkspaceRespVO respVO = sessionService.getSessionWorkspaceMy(USER_ID, id);
        // 断言：不可用、可上传、空列表；不创建工作目录
        assertFalse(respVO.getAvailable());
        assertTrue(respVO.getWritable());
        assertNull(respVO.getReason());
        assertTrue(respVO.getFiles().isEmpty());
        verify(sandboxInstanceService).getSessionWorkspace(any(), any(), eq(false));
        verify(sandboxInstanceService, never()).getSessionWorkspace(any(), any(), eq(true));
    }

    @Test
    public void testGetSessionWorkspaceMy_notOwner() {
        // mock 数据
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));

        // 调用，并断言异常：其他用户的会话
        assertServiceException(() -> sessionService.getSessionWorkspaceMy(200L, id), SESSION_NOT_EXISTS);
        verifyNoInteractions(sandboxInstanceService);
    }

    @Test
    public void testUploadSessionWorkspaceFileMy_subAgentReadOnly() {
        // mock 数据：子 Agent 会话只读
        Long rootId = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));
        Long childId = insertSubAgentSession(USER_ID, rootId);

        // 调用，并断言异常
        assertServiceException(() -> sessionService.uploadSessionWorkspaceFileMy(USER_ID, childId, null,
                new MockMultipartFile("file", "a.txt", null, "a".getBytes(StandardCharsets.UTF_8)), false),
                SESSION_SUB_AGENT_READ_ONLY);
        verifyNoInteractions(sandboxInstanceService, redissonClient);
    }

    @Test
    public void testGetSessionWorkspaceMy_success(@TempDir Path root) throws Exception {
        // mock 数据：会话已有工作目录，其中有 2001 个文件
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));
        for (int i = 0; i < 2001; i++) {
            Files.write(root.resolve("f" + i + ".txt"), new byte[0]);
        }
        // mock 方法
        when(agentService.getAgent(AGENT_ID)).thenReturn(new AiAgentDO().setId(AGENT_ID).setSandboxConfigId(1L));
        when(sandboxInstanceService.getSessionWorkspace(any(), any(), eq(false))).thenReturn(new AiSandboxWorkspaceBO()
                .setSessionWorkspacePath(root).setWorkingDirectory("/workspace")
                .setBackendType(AiSandboxBackendTypeEnum.DOCKER.getType()));

        // 调用
        AiSessionWorkspaceRespVO respVO = sessionService.getSessionWorkspaceMy(USER_ID, id);
        // 断言：全部列出
        assertTrue(respVO.getAvailable());
        assertTrue(respVO.getWritable());
        assertEquals(AiSandboxBackendTypeEnum.DOCKER.getType(), respVO.getBackendType());
        assertEquals("/workspace", respVO.getWorkingDirectory());
        assertEquals(2001, respVO.getFiles().size());
    }

    @Test
    public void testUploadSessionWorkspaceFileMy_generating() throws Exception {
        // mock 数据：会话还没有沙箱实例，回复生成中
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));
        insertMessage(id, AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        // mock 方法：取得会话级的锁
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("ai1:session:workspace-initialize-lock:" + id)).thenReturn(lock);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        // 调用，并断言异常：不抢着分配实例，提示稍后再试
        assertServiceException(() -> sessionService.uploadSessionWorkspaceFileMy(USER_ID, id, null,
                new MockMultipartFile("file", "a.txt", null, "a".getBytes(StandardCharsets.UTF_8)), false),
                SESSION_WORKSPACE_UNAVAILABLE, "回复生成中，工作目录正在准备，请稍后重试");
        // 断言：可中断地等待锁，之后释放；不分配实例
        verify(lock).lockInterruptibly();
        verify(lock).unlock();
        verify(sandboxInstanceService, never()).getSessionWorkspace(any(), any(), eq(true));
    }

    @Test
    public void testUploadSessionWorkspaceFileMy_interrupted() throws Exception {
        // mock 数据：会话还没有沙箱实例
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));
        // mock 方法：等待会话级的锁时被中断
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock("ai1:session:workspace-initialize-lock:" + id)).thenReturn(lock);
        doThrow(new InterruptedException()).when(lock).lockInterruptibly();

        // 调用，并断言异常
        assertServiceException(() -> sessionService.uploadSessionWorkspaceFileMy(USER_ID, id, null,
                new MockMultipartFile("file", "a.txt", null, "a".getBytes(StandardCharsets.UTF_8)), false),
                SESSION_WORKSPACE_UNAVAILABLE, "上传已中断，请重试");
        // 断言：保留中断标记（同时清除，不影响后续用例）；没有取得锁，不释放、不分配实例
        assertTrue(Thread.interrupted());
        verify(lock, never()).unlock();
        verify(sandboxInstanceService, never()).getSessionWorkspace(any(), any(), eq(true));
    }

    @Test
    public void testGetSessionWorkspaceFileMy_unavailable() {
        // mock 数据：会话还没有工作目录
        Long id = sessionService.createSessionMy(USER_ID, new AiSessionCreateMyReqVO().setAgentId(AGENT_ID));

        // 调用，并断言异常
        assertServiceException(() -> sessionService.getSessionWorkspaceFileMy(USER_ID, id, "a.txt"),
                SESSION_WORKSPACE_UNAVAILABLE, "会话还没有工作目录");
    }

    @Test
    public void testLockSession() {
        // mock 数据
        Long id = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        LocalDateTime updateTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        AiSessionDO updateObj = new AiSessionDO().setId(id);
        updateObj.setUpdateTime(updateTime);
        sessionMapper.updateById(updateObj);

        // 会话存在：锁定成功，不刷新活跃时间
        assertTrue(sessionService.lockSession(id));
        assertEquals(updateTime, sessionMapper.selectById(id).getUpdateTime());
        // 会话已删除：返回 false
        sessionMapper.deleteById(id);
        assertFalse(sessionService.lockSession(id));
    }

    @Test
    public void testGetSessionListByUserId_pinnedFirst() {
        // mock 数据
        Long id1 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long id2 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(200L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long id4 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(2L));
        sessionService.updateSessionMy(100L, new AiSessionUpdateMyReqVO().setId(id1).setPinned(true));

        // 调用：按 Agent 筛选，置顶在前
        List<AiSessionDO> list = sessionService.getSessionListByUserId(100L, 1L);
        // 断言
        assertEquals(Arrays.asList(id1, id2), list.stream().map(AiSessionDO::getId).collect(Collectors.toList()));

        // 调用：不传 Agent 时返回本人全部会话
        list = sessionService.getSessionListByUserId(100L, null);
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(id1, id2, id4)),
                new HashSet<>(list.stream().map(AiSessionDO::getId).collect(Collectors.toList())));
    }

    @Test
    public void testGetSessionListByAgentIdAndUserId() {
        // mock 数据
        Long id1 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long id2 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(200L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(2L));

        // 调用
        List<AiSessionDO> list = sessionService.getSessionListByAgentIdAndUserId(1L, 100L);
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(id1, id2)),
                new HashSet<>(list.stream().map(AiSessionDO::getId).collect(Collectors.toList())));
    }

    @Test
    public void testGetUserIdListByAgentId() {
        // mock 数据
        sessionService.createSessionMy(200L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(300L, new AiSessionCreateMyReqVO().setAgentId(2L));

        // 调用：去重并按用户编号升序
        List<Long> userIdListByAgentId = sessionService.getUserIdListByAgentId(1L);
        // 断言
        assertEquals(Arrays.asList(100L, 200L), userIdListByAgentId);
    }

    @Test
    public void testGetSessionPage() {
        // mock 数据
        Long id1 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        Long id2 = sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(2L));
        Long id3 = sessionService.createSessionMy(200L, new AiSessionCreateMyReqVO().setAgentId(2L));

        // 调用：不传 Agent 时跨 Agent 查询
        PageResult<AiSessionDO> pageResult = sessionService.getSessionPage(new AiSessionPageReqVO());
        // 断言
        assertEquals(Arrays.asList(id3, id2, id1), pageResult.getList().stream().map(AiSessionDO::getId).collect(Collectors.toList()));

        // 调用：按 Agent、用户筛选
        pageResult = sessionService.getSessionPage(new AiSessionPageReqVO().setAgentId(2L).setUserId(100L));
        // 断言
        assertEquals(Collections.singletonList(id2), pageResult.getList().stream().map(AiSessionDO::getId).collect(Collectors.toList()));
    }

    // ========== 子 Agent：创建 ==========

    @Test
    public void testCreateSubAgentSession() {
        AiSessionDO parent = insertSession(null, null);
        AiSessionMessageDO parentMessage = insertMessage(parent.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null);
        when(modelService.validateChatModel(10L, 20L)).thenReturn(new AiModelDO().setId(20L).setModel("gpt-4o"));
        AiAgentDO agent = new AiAgentDO().setId(CHILD_AGENT_ID).setProviderId(10L).setModelId(20L).setWebSearchEnabled(true);
        AiToolContext context = AiToolContext.builder().userId(USER_ID).sessionId(parent.getId())
                .messageId(parentMessage.getId()).webSearch(true).build();

        // 后台执行：子会话关联父链，等待通知；提问 + assistant 占位
        AiSessionMessageDO message = sessionService.createSubAgentSession(context, "call_1", agent,
                " 调研\n竞品 ", "调研 A 与 B", true);
        AiSessionDO child = sessionMapper.selectById(message.getSessionId());
        assertEquals(USER_ID, child.getUserId());
        assertEquals(CHILD_AGENT_ID, child.getAgentId());
        assertEquals("调研竞品", child.getTitle());
        assertTrue(child.getWebSearch());
        assertEquals(parent.getId(), child.getParentSessionId());
        assertEquals(parentMessage.getId(), child.getParentMessageId());
        assertEquals("call_1", child.getParentToolCallId());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(), child.getNoticeStatus());
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(child.getId());
        assertEquals(2, messages.size());
        assertEquals("调研 A 与 B", AiSessionUtils.getText(messages.get(0).getParts()));
        assertEquals("gpt-4o", messages.get(0).getModel());
        assertEquals(message.getId(), messages.get(1).getId());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), messages.get(1).getStatus());

        // 同步执行：不等待通知
        AiSessionMessageDO sync = sessionService.createSubAgentSession(context, "call_2", agent, "调研", "调研", false);
        assertNull(sessionMapper.selectById(sync.getSessionId()).getNoticeStatus());

        // 上层回复已结束：不再创建
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(parentMessage.getId())
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        assertThrows(IllegalStateException.class, () -> sessionService.createSubAgentSession(context, "call_3",
                agent, "调研", "调研", true));
    }

    @Test
    public void testGetSubAgentChain() {
        AiSessionDO root = insertSession(null, null);
        AiSessionDO child = insertSession(root.getId(), null);
        AiSessionDO grandchild = insertSession(child.getId(), null);

        assertEquals(new AiSessionSubAgentChainBO().setDepth(0).setRootSessionId(root.getId()), sessionService.getSubAgentChain(root));
        assertEquals(new AiSessionSubAgentChainBO().setDepth(2).setRootSessionId(root.getId()), sessionService.getSubAgentChain(grandchild));
        // 上层已删除：链路异常，按已达上限处理，不再提供 call_agent
        sessionMapper.deleteById(root.getId());
        assertEquals(aiProperties.getSession().getSubAgent().getMaxDepth(), sessionService.getSubAgentChain(grandchild).getDepth());
    }

    // ========== 子 Agent：通知 ==========

    @Test
    public void testConsumeNotices() {
        AiSessionDO root = insertSession(null, null);
        AiSessionMessageDO reply = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, "正在处理");
        // 已结束的后台子会话
        AiSessionDO finished = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        AiSessionMessageDO finishedMessage = insertMessage(finished.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "结论：A 更快");
        // 仍在生成的后台子会话、已结束的同步子会话：都不通知
        AiSessionDO generating = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        insertMessage(generating.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        AiSessionDO sync = insertSession(root.getId(), null);
        insertMessage(sync.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "同步结果");
        when(agentService.getAgentMap(any())).thenReturn(ImmutableMap.of(CHILD_AGENT_ID, new AiAgentDO().setId(CHILD_AGENT_ID).setName("调研")));

        List<AiSessionMessageDO.Notice> notices = sessionService.consumeSubAgentNoticeList(root.getId(), reply.getId());

        assertEquals(1, notices.size());
        AiSessionMessageDO.Notice notice = notices.get(0);
        assertEquals(finished.getId(), notice.getSessionId());
        assertEquals(finishedMessage.getId(), notice.getMessageId());
        assertEquals("call_" + finished.getId(), notice.getToolCallId());
        assertEquals("调研", notice.getAgentName());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), notice.getStatus());
        assertEquals("结论：A 更快", notice.getText());
        // 已通知，并与「已通知」一起落到读取它的回复：原有分块不变，通知分块按子会话消息编号固定
        assertEquals(AiSessionNoticeStatusEnum.NOTIFIED.getStatus(), sessionMapper.selectById(finished.getId()).getNoticeStatus());
        List<AiSessionMessageDO.Part> parts = sessionMessageMapper.selectById(reply.getId()).getParts();
        assertEquals(2, parts.size());
        assertEquals("正在处理", parts.get(0).getText());
        assertEquals("notice-" + finishedMessage.getId(), parts.get(1).getId());
        assertEquals("结论：A 更快", parts.get(1).getNotice().getText());
        // 不再重复读取
        assertTrue(sessionService.consumeSubAgentNoticeList(root.getId(), reply.getId()).isEmpty());
        assertEquals(2, sessionMessageMapper.selectById(reply.getId()).getParts().size());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(), sessionMapper.selectById(generating.getId()).getNoticeStatus());
    }

    @Test
    public void testConsumeNotices_replyFinished() {
        // 读取通知的回复已结束：不读取，结果保留到之后的轮次
        AiSessionDO root = insertSession(null, null);
        AiSessionMessageDO reply = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.STOPPED, "已停止");
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());

        assertTrue(sessionService.consumeSubAgentNoticeList(root.getId(), reply.getId()).isEmpty());
        assertEquals(AiSessionNoticeStatusEnum.PENDING.getStatus(),
                sessionMapper.selectById(childMessage.getSessionId()).getNoticeStatus());
        assertEquals(1, sessionMessageMapper.selectById(reply.getId()).getParts().size());
    }

    // ========== 子 Agent：自动续轮 ==========

    @Test
    public void testHandleAssistantMessageFinished_wakeRoot() {
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        LocalDateTime oldTime = setUpdateTime(root.getId());

        // 后台子 Agent 结束、根会话空闲：创建续轮占位并投递，刷新根会话的活跃时间
        sessionService.handleAssistantMessageFinished(childMessage.getId());

        AiSessionMessageDO wake = getLastMessage(root.getId());
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), wake.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), wake.getStatus());
        assertTrue(sessionMapper.selectById(root.getId()).getUpdateTime().isAfter(oldTime));
        verify(sessionStreamRuntime).submitModelOnly(wake.getId(), AGENT_ID, root.getId());
        // 触发根会话跟随中的连接转发续轮；向根会话下发子 Agent 结束（只含界面用到的子会话、终态、Token）；子会话本身不通知
        verify(sessionEventManager, atLeastOnce()).publish(root.getId());
        verify(sessionEventManager, never()).publish(childMessage.getSessionId());
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(sessionEventManager).publishSubAgent(eq(root.getId()), eventCaptor.capture());
        Map<?, ?> event = (Map<?, ?>) eventCaptor.getValue();
        assertEquals(ImmutableSet.of("sessionId", "status", "totalTokens"), event.keySet());
        assertEquals(childMessage.getSessionId(), event.get("sessionId"));
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), event.get("status"));

        // 已有生成中、已开始执行（结果流已存在）的回复：不重复续轮；重复检查（例如接管时）也是幂等的
        when(sessionStreamRuntime.isResultStreamExists(wake.getId())).thenReturn(true);
        sessionService.handleAssistantMessageFinished(childMessage.getId());
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testHandleAssistantMessageFinished_rootFinished() {
        // 根会话的回复结束时，已有结束的后台结果：续轮
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        insertFinishedBackgroundChild(root.getId());

        sessionService.handleAssistantMessageFinished(getLastMessage(root.getId()).getId());

        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(root.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_failedOrStoppedRoot() {
        // 本轮回复失败、已停止（含不能再回答的提问）：之后结束的后台结果仍然续轮
        AiSessionDO failedRoot = insertIdleRoot(AiSessionMessageStatusEnum.FAILED);
        sessionService.handleAssistantMessageFinished(insertFinishedBackgroundChild(failedRoot.getId()).getId());
        AiSessionDO stoppedRoot = insertSession(null, null);
        insertMessage(stoppedRoot.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertAskMessage(stoppedRoot.getId(), AiSessionMessageStatusEnum.STOPPED, false);
        sessionService.handleAssistantMessageFinished(insertFinishedBackgroundChild(stoppedRoot.getId()).getId());

        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(failedRoot.getId()));
        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(stoppedRoot.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_askPending() {
        // 最后一条回复是仍可回答的提问：等待回答，不续轮
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO ask = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, false);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        sessionService.handleAssistantMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());
        // 仍向根会话下发子 Agent 结束，更新卡片；没有续轮，不触发转发新的回复
        verify(sessionEventManager).publishSubAgent(eq(root.getId()), any());
        verify(sessionEventManager, never()).publish(any());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), getLastMessage(root.getId()).getStatus());

        // 回答后的续接结束：续轮，结果接在原工具结果之后
        sessionMessageMapper.deleteById(ask.getId());
        AiSessionMessageDO answered = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        AiSessionMessageDO continuation = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "按回答继续");
        linkContinuation(answered, continuation.getId());
        sessionService.handleAssistantMessageFinished(continuation.getId());
        verify(sessionStreamRuntime).submitModelOnly(any(), eq(AGENT_ID), eq(root.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_maxWakes() {
        int maxWakes = aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
        // 回答提问后的续接不计入自动续轮：本轮回复 + (提问、续接) + (max - 1) 次自动续轮，仍可再续轮一次
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO answered = insertAskMessage(root.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        linkContinuation(answered, insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.SUCCESS, "按回答继续").getId());
        for (int i = 0; i < maxWakes - 1; i++) {
            insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "续轮");
        }
        sessionService.handleAssistantMessageFinished(insertFinishedBackgroundChild(root.getId()).getId());
        AiSessionMessageDO wake = getLastMessage(root.getId());
        verify(sessionStreamRuntime).submitModelOnly(wake.getId(), AGENT_ID, root.getId());

        // 自动续轮已达上限：不再续轮，结果保留到下一轮
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(wake.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        sessionService.handleAssistantMessageFinished(insertFinishedBackgroundChild(root.getId()).getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testHandleAssistantMessageFinished_notRoot() {
        // A → B → C：C 结束时 B 已结束，B 不重开，A 也不越级续轮
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionDO middle = insertSession(root.getId(), null);
        insertMessage(middle.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "子任务");
        insertMessage(middle.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "已后台启动 C");
        sessionService.handleAssistantMessageFinished(insertFinishedBackgroundChild(middle.getId()).getId());

        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(middle.getId()).size());
        // 子 Agent 结束沿父链送到根会话 A（A 页面里打开着的 B 抽屉据此回读 C 的卡片）；不改变模型侧：A 不续轮、B 不重开
        verify(sessionEventManager).publishSubAgent(eq(root.getId()), any());
        verify(sessionEventManager, never()).publishSubAgent(eq(middle.getId()), any());
        verify(sessionEventManager, never()).publish(any());
    }

    @Test
    public void testWakeAfterMessageFinished_resubmitFailedKeepsGenerating() {
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        // 第一次投递成功：任务已入队，worker 还没创建结果流
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        AiSessionMessageDO wake = getLastMessage(root.getId());
        int count = sessionMessageMapper.selectListBySessionId(root.getId()).size();

        // 确认前的检查按同一编号补投，补投超时（结果不确定）：原样抛出，任务记录保留；占位不终态化
        doThrow(new RedisTimeoutException("XADD 超时")).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        assertThrows(RedisTimeoutException.class, () -> sessionService.wakeAfterMessageFinished(childMessage.getId()));
        // 兄弟子 Agent 结束时的检查同样失败：只记录日志
        sessionService.handleAssistantMessageFinished(childMessage.getId());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), sessionMessageMapper.selectById(wake.getId()).getStatus());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());

        // 接管时恢复：仍按同一编号补投，不创建新占位
        doNothing().when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(4)).submitModelOnly(wake.getId(), AGENT_ID, root.getId());
        verify(sessionStreamRuntime, times(4)).submitModelOnly(any(), any(), any());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());

        // 原先入队的 worker 照常生成：读取通知、回填终态都成功
        assertEquals(1, sessionService.consumeSubAgentNoticeList(root.getId(), wake.getId()).size());
        assertEquals(1, sessionMessageMapper.updateByIdAndStatus(wake.getId(), AiSessionMessageStatusEnum.GENERATING.getStatus(),
                new AiSessionMessageDO().setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())));
    }

    @Test
    public void testHandleAssistantMessageFinished_placeholderCommittedBeforeSubmit() {
        // 子 Agent 在事务内回填终态，提交回调中续轮：投递时同库的新连接已能读到占位
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionDO child = insertSession(root.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        AiSessionMessageDO childMessage = insertMessage(child.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, "结论");
        List<AiSessionMessageDO> visible = new ArrayList<>();
        doAnswer(invocation -> {
            visible.add(newTransactionTemplate().execute(status -> sessionMessageMapper.selectById(invocation.getArgument(0))));
            return null;
        }).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        // 通知根会话时：新连接读到的最后一条是续轮占位，子会话的回复已是终态
        List<AiSessionMessageDO> notified = new ArrayList<>();
        doAnswer(invocation -> {
            notified.add(newTransactionTemplate().execute(status -> getLastMessage(root.getId())));
            assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), newTransactionTemplate().execute(status ->
                    sessionMessageMapper.selectById(childMessage.getId())).getStatus());
            return null;
        }).when(sessionEventManager).publish(root.getId());
        // 下发子 Agent 结束时：续轮占位同样已提交，连接复查时能读到
        doAnswer(invocation -> {
            notified.add(newTransactionTemplate().execute(status -> getLastMessage(root.getId())));
            return null;
        }).when(sessionEventManager).publishSubAgent(eq(root.getId()), any());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            sessionMessageMapper.updateById(new AiSessionMessageDO().setId(childMessage.getId())
                    .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
            sessionService.handleAssistantMessageFinished(childMessage.getId());
            // 事务内不通知：前端此时回读不到终态
            verifyNoInteractions(sessionEventManager);
        });

        assertEquals(1, visible.size());
        assertNotNull(visible.get(0));
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), visible.get(0).getStatus());
        assertEquals(root.getId(), visible.get(0).getSessionId());
        assertEquals(2, notified.size());
        notified.forEach(message -> assertEquals(visible.get(0).getId(), message.getId()));
    }

    @Test
    public void testHandleAssistantMessageFinished_submitFailedAfterCommit() {
        // 提交回调中投递失败：占位已在独立事务提交，保持生成中，不标记失败
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        doThrow(new RedisTimeoutException("XADD 超时")).when(sessionStreamRuntime).submitModelOnly(any(), any(), any());

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                sessionService.handleAssistantMessageFinished(childMessage.getId()));

        AiSessionMessageDO wake = newTransactionTemplate().execute(status -> getLastMessage(root.getId()));
        assertNotNull(wake);
        assertEquals(AiSessionMessageRoleEnum.ASSISTANT.getRole(), wake.getRole());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), wake.getStatus());
        // 确认任务前的检查：按同一编号补投
        doNothing().when(sessionStreamRuntime).submitModelOnly(any(), any(), any());
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(2)).submitModelOnly(wake.getId(), AGENT_ID, root.getId());
    }

    @Test
    public void testWakeAfterMessageFinished_resubmitUnsubmittedRound() {
        int maxWakes = aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
        // 本轮回复 + (max - 1) 次已结束的自动续轮 + 第 max 次：占位已提交、投递前进程退出，结果流不存在
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        for (int i = 0; i < maxWakes - 1; i++) {
            insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "续轮");
        }
        AiSessionMessageDO unsubmitted = insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        int count = sessionMessageMapper.selectListBySessionId(root.getId()).size();
        LocalDateTime oldTime = setUpdateTime(root.getId());

        // 接管原任务、确认前的检查：按同一编号重新投递；已批准的续轮不受上限影响，也不再创建新占位、刷新活跃时间
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime).submitModelOnly(unsubmitted.getId(), AGENT_ID, root.getId());
        assertEquals(count, sessionMessageMapper.selectListBySessionId(root.getId()).size());
        assertEquals(oldTime, sessionMapper.selectById(root.getId()).getUpdateTime());

        // 已开始执行（结果流已存在）：不再投递
        when(sessionStreamRuntime.isResultStreamExists(unsubmitted.getId())).thenReturn(true);
        sessionService.wakeAfterMessageFinished(childMessage.getId());
        verify(sessionStreamRuntime, times(1)).submitModelOnly(any(), any(), any());
    }

    @Test
    public void testWakeAfterMessageFinished_notResubmitReplyOrContinuation() {
        // 用户发送的本轮回复仍在生成中（结果流不存在）：不是自动续轮，不重新投递，由它在工具调用之间读取
        AiSessionDO replying = insertSession(null, null);
        insertMessage(replying.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertMessage(replying.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        sessionService.wakeAfterMessageFinished(insertFinishedBackgroundChild(replying.getId()).getId());

        // 回答提问后的续接仍在生成中：由回答的恢复投递，续轮不重新投递
        AiSessionDO continuing = insertSession(null, null);
        insertMessage(continuing.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        AiSessionMessageDO answered = insertAskMessage(continuing.getId(), AiSessionMessageStatusEnum.SUCCESS, true);
        linkContinuation(answered, insertMessage(continuing.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null).getId());
        sessionService.wakeAfterMessageFinished(insertFinishedBackgroundChild(continuing.getId()).getId());

        verify(sessionStreamRuntime, never()).submitModelOnly(any(), any(), any());
        assertEquals(2, sessionMessageMapper.selectListBySessionId(replying.getId()).size());
        assertEquals(3, sessionMessageMapper.selectListBySessionId(continuing.getId()).size());
    }

    // ========== 子 Agent：跟随 ==========

    @Test
    public void testHasPendingSubAgent_generating() {
        // 没有子 Agent：不等待
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        assertFalse(sessionService.hasPendingSubAgent(root.getId()));

        // A → B → C：B 已结束、C 仍在生成：等待（C 结束要送到 A 页面）
        AiSessionDO middle = insertSession(root.getId(), null);
        insertMessage(middle.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "已后台启动 C");
        AiSessionDO leaf = insertSession(middle.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus());
        AiSessionMessageDO leafMessage = insertMessage(leaf.getId(), AiSessionMessageRoleEnum.ASSISTANT,
                AiSessionMessageStatusEnum.GENERATING, null);
        assertTrue(sessionService.hasPendingSubAgent(root.getId()));

        // C 结束：B 已结束不会重开，A 没有待通知的结果，不再等待
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(leafMessage.getId())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        assertFalse(sessionService.hasPendingSubAgent(root.getId()));
    }

    @Test
    public void testHasPendingSubAgent_maxDepth() {
        // 超出最大嵌套深度的层级不再向下查：链路异常，避免无界查询
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        Long parentId = root.getId();
        for (int i = 0; i < maxDepth; i++) {
            parentId = insertSession(parentId, null).getId();
        }
        AiSessionDO tooDeep = insertSession(parentId, null);
        insertMessage(tooDeep.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        assertFalse(sessionService.hasPendingSubAgent(root.getId()));
        // 最深一层仍在范围内
        insertMessage(parentId, AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.GENERATING, null);
        assertTrue(sessionService.hasPendingSubAgent(root.getId()));
    }

    @Test
    public void testHasPendingSubAgent_finishedPending() {
        // 后台子 Agent 已结束、尚未通知，根会话空闲：续轮占位还没创建，等待
        AiSessionDO root = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        AiSessionMessageDO childMessage = insertFinishedBackgroundChild(root.getId());
        assertTrue(sessionService.hasPendingSubAgent(root.getId()));

        // 已通知（续轮读取过）：不再等待
        sessionMapper.updateNoticeStatusByIdAndNoticeStatus(childMessage.getSessionId(),
                AiSessionNoticeStatusEnum.PENDING.getStatus(), AiSessionNoticeStatusEnum.NOTIFIED.getStatus());
        assertFalse(sessionService.hasPendingSubAgent(root.getId()));
    }

    @Test
    public void testHasPendingSubAgent_wakeBlocked() {
        // 最后一条回复是仍可回答的提问：不会续轮，结果保留到下一轮，不等待
        AiSessionDO askRoot = insertSession(null, null);
        insertMessage(askRoot.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertAskMessage(askRoot.getId(), AiSessionMessageStatusEnum.SUCCESS, false);
        insertFinishedBackgroundChild(askRoot.getId());
        assertFalse(sessionService.hasPendingSubAgent(askRoot.getId()));

        // 自动续轮次数已达上限：同样不等待
        int maxWakes = aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
        AiSessionDO limitRoot = insertIdleRoot(AiSessionMessageStatusEnum.SUCCESS);
        for (int i = 0; i < maxWakes; i++) {
            insertMessage(limitRoot.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "续轮");
        }
        insertFinishedBackgroundChild(limitRoot.getId());
        assertFalse(sessionService.hasPendingSubAgent(limitRoot.getId()));
    }

    // ========== 子 Agent：工具方法 ==========

    private AiSessionDO insertIdleRoot(AiSessionMessageStatusEnum lastStatus) {
        AiSessionDO root = insertSession(null, null);
        insertMessage(root.getId(), AiSessionMessageRoleEnum.USER, AiSessionMessageStatusEnum.SUCCESS, "帮我调研");
        insertMessage(root.getId(), AiSessionMessageRoleEnum.ASSISTANT, lastStatus, "已在后台调研");
        return root;
    }

    private AiSessionMessageDO insertFinishedBackgroundChild(Long parentSessionId) {
        AiSessionDO child = insertSession(parentSessionId, AiSessionNoticeStatusEnum.PENDING.getStatus());
        return insertMessage(child.getId(), AiSessionMessageRoleEnum.ASSISTANT, AiSessionMessageStatusEnum.SUCCESS, "结论");
    }

    private AiSessionMessageDO insertAskMessage(Long sessionId, AiSessionMessageStatusEnum status, boolean answered) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                .setArguments("{}").setQuestions(new ArrayList<>(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个？", "方案",
                        ImmutableList.of(new AiSessionMessageDO.AskOption("A", "快")), false))));
        if (answered) {
            AiSessionMessageDO.AskAnswer answer = new AiSessionMessageDO.AskAnswer();
            answer.setOptions(ImmutableList.of("A"));
            ask.setAnswers(ImmutableList.of(answer));
        }
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status.getStatus())
                .setParts(new ArrayList<>(ImmutableList.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask)))));
        sessionMessageMapper.insert(message);
        return message;
    }

    private void linkContinuation(AiSessionMessageDO askMessage, Long continuationMessageId) {
        AiAskQuestionUtils.getAsk(askMessage.getParts()).setContinuationMessageId(continuationMessageId);
        sessionMessageMapper.updateById(new AiSessionMessageDO().setId(askMessage.getId()).setParts(askMessage.getParts()));
    }

    private TransactionTemplate newTransactionTemplate() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private AiSessionDO insertSession(Long parentSessionId, Integer noticeStatus) {
        AiSessionDO session = new AiSessionDO().setUserId(USER_ID).setTitle("会话").setPinned(false).setWebSearch(false)
                .setAgentId(parentSessionId == null ? AGENT_ID : CHILD_AGENT_ID)
                .setParentSessionId(parentSessionId).setNoticeStatus(noticeStatus);
        sessionMapper.insert(session);
        if (parentSessionId != null) {
            sessionMapper.updateById(new AiSessionDO().setId(session.getId()).setParentMessageId(1L)
                    .setParentToolCallId("call_" + session.getId()));
        }
        return session;
    }

    private AiSessionMessageDO insertMessage(Long sessionId, AiSessionMessageRoleEnum role,
                                             AiSessionMessageStatusEnum status, String text) {
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId).setRole(role.getRole())
                .setStatus(status.getStatus()).setParts(text != null ? AiSessionUtils.buildTextParts(text) : new ArrayList<>());
        sessionMessageMapper.insert(message);
        return message;
    }

    private LocalDateTime setUpdateTime(Long sessionId) {
        LocalDateTime oldTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        sessionMapper.update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, sessionId)
                .set(AiSessionDO::getUpdateTime, oldTime));
        return oldTime;
    }

    private AiSessionMessageDO getLastMessage(Long sessionId) {
        List<AiSessionMessageDO> messages = sessionMessageMapper.selectListBySessionId(sessionId);
        return messages.get(messages.size() - 1);
    }

}
