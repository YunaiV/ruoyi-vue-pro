package cn.iocoder.yudao.module.ai.service.memory;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiAgentMemoryArchiveServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class AiAgentMemoryArchiveServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long AGENT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final List<Long> SESSION_IDS = List.of(10L, 11L);

    @InjectMocks
    private AiAgentMemoryArchiveServiceImpl memoryArchiveService;

    @Spy
    private AiMemoryLockRedisDAO memoryLockRedisDAO;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock archiveLock;
    @Mock
    private RLock snapshotLock;
    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @Mock
    private AiAgentService agentService;
    @Mock
    private AiSessionService sessionService;
    @Mock
    private AiSessionMessageService sessionMessageService;
    @Mock
    private AiAgentMemoryService memoryService;
    @Mock
    private AiMemoryTool memoryTool;
    @Mock
    private AiSessionStreamRuntime sessionStreamRuntime;

    @BeforeEach
    public void before() {
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 归档锁、快照锁
        ReflectionTestUtils.setField(memoryLockRedisDAO, "redissonClient", redissonClient);
        lenient().when(redissonClient.getLock("ai:memory:archive-lock:" + TENANT_ID)).thenReturn(archiveLock);
        lenient().when(archiveLock.tryLock()).thenReturn(true);
        lenient().when(archiveLock.isHeldByCurrentThread()).thenReturn(true);
        lenient().when(redissonClient.getLock("ai:memory:snapshot-lock:" + AGENT_ID + ":" + USER_ID)).thenReturn(snapshotLock);
        lenient().when(sessionService.getSessionListByAgentIdAndUserId(AGENT_ID, USER_ID)).thenReturn(List.of(
                new AiSessionDO().setId(10L), new AiSessionDO().setId(11L)));
    }

    @AfterEach
    public void after() {
        TenantContextHolder.clear();
    }

    @Test
    public void testArchive_locked() {
        // mock 其他节点归档中
        when(archiveLock.tryLock()).thenReturn(false);

        // 调用，并断言
        assertEquals(0, memoryArchiveService.archiveMemory());
        verifyNoInteractions(agentService, memoryTool);
        verify(archiveLock, never()).unlock();
    }

    @Test
    public void testArchive_lockNotHeld() {
        // mock 方法：归档结束时锁已不属于当前线程
        when(agentService.getAgentListByMemoryEnabled()).thenReturn(List.of());
        when(archiveLock.isHeldByCurrentThread()).thenReturn(false);

        // 调用，并断言：不释放其他线程持有的锁
        assertEquals(0, memoryArchiveService.archiveMemory());
        verify(archiveLock, never()).unlock();
    }

    @Test
    public void testArchive_onlyMemoryEnabled() {
        // mock 方法：只遍历开启记忆的 Agent（由 Service 过滤）
        AiAgentDO agent = buildAgent();
        when(agentService.getAgentListByMemoryEnabled()).thenReturn(List.of(agent));
        when(sessionService.getUserIdListByAgentId(AGENT_ID)).thenReturn(List.of(USER_ID));
        mockNewMessages(0L, null, List.of(buildMessage(12L), buildMessage(13L)));
        when(memoryTool.generate(eq(agent), eq(USER_ID), isNull(), anyList(), eq(2000))).thenReturn("## 用户画像\n- 程序员");
        when(memoryService.createMemoryIfAgentExists(any())).thenReturn(true);

        // 调用
        int count = memoryArchiveService.archiveMemory();
        // 断言：首次归档插入，水位线为本批最后一条
        assertEquals(1, count);
        verify(sessionService, never()).getUserIdListByAgentId(2L);
        verify(sessionService, never()).getUserIdListByAgentId(3L);
        verify(memoryService).createMemoryIfAgentExists(argThat(memory -> AGENT_ID.equals(memory.getAgentId())
                && USER_ID.equals(memory.getUserId()) && "## 用户画像\n- 程序员".equals(memory.getContent())
                && Long.valueOf(13L).equals(memory.getLastMessageId())));
        verify(archiveLock).unlock();
    }

    @Test
    public void testArchive_userFailedNotAffectOthers() {
        // mock 方法：第一个用户生成失败，第二个用户无新消息
        when(agentService.getAgentListByMemoryEnabled()).thenReturn(List.of(buildAgent()));
        when(sessionService.getUserIdListByAgentId(AGENT_ID)).thenReturn(List.of(USER_ID, 200L));
        mockNewMessages(0L, null, List.of(buildMessage(12L)));
        when(memoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenThrow(new IllegalStateException("模型超时"));
        when(redissonClient.getLock("ai:memory:snapshot-lock:" + AGENT_ID + ":200")).thenReturn(snapshotLock);

        // 调用
        int count = memoryArchiveService.archiveMemory();
        // 断言：不推进水位线，下次重试
        assertEquals(0, count);
        verify(memoryService).getMemoryByAgentIdAndUserId(AGENT_ID, 200L);
        verify(memoryService, never()).createMemoryIfAgentExists(any());
        verify(memoryService, never()).updateMemoryIfUnchanged(any(), any(), any());
        verify(archiveLock).unlock();
    }

    @Test
    public void testArchiveOne_safePrefix() {
        // mock 方法：水位线之后有生成中的消息，只读取它之前的已完成消息
        AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).agentId(AGENT_ID).userId(USER_ID)
                .content("旧记忆").lastMessageId(11L).build();
        when(memoryService.getMemoryByAgentIdAndUserId(AGENT_ID, USER_ID)).thenReturn(memory);
        mockNewMessages(11L, 20L, List.of(buildMessage(12L), buildMessage(13L)));
        when(memoryTool.generate(any(), eq(USER_ID), eq("旧记忆"), anyList(), eq(2000))).thenReturn("新记忆");
        when(memoryService.updateMemoryIfUnchanged(memory, "新记忆", 13L)).thenReturn(true);

        // 调用，并断言
        assertTrue(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        // 断言：孤儿收尾在快照锁外，持有快照锁读取，模型在锁外调用
        InOrder inOrder = inOrder(sessionStreamRuntime, snapshotLock, sessionMessageService, memoryTool);
        inOrder.verify(sessionStreamRuntime).failStaleMessage(argThat(message -> Long.valueOf(20L).equals(message.getId())));
        inOrder.verify(snapshotLock).lock();
        inOrder.verify(sessionMessageService).getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                AiSessionMessageStatusEnum.SUCCESS.getStatus(), 11L, 20L, AiAgentMemoryArchiveServiceImpl.BATCH_SIZE);
        inOrder.verify(snapshotLock).unlock();
        inOrder.verify(memoryTool).generate(any(), any(), any(), anyList(), anyInt());
    }

    @Test
    public void testArchiveOne_snapshotReadFailed() {
        // mock 方法：持有快照锁读取新消息时失败
        when(sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                AiSessionMessageStatusEnum.SUCCESS.getStatus(), 0L, null, AiAgentMemoryArchiveServiceImpl.BATCH_SIZE))
                .thenThrow(new IllegalStateException("数据库超时"));

        // 调用，并断言：异常抛出，快照锁仍释放
        assertThrows(IllegalStateException.class, () -> memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verify(snapshotLock).lock();
        verify(snapshotLock).unlock();
        verifyNoInteractions(memoryTool);
    }

    @Test
    public void testArchiveOne_noNewMessages() {
        // mock 方法
        mockNewMessages(0L, null, List.of());

        // 调用，并断言
        assertFalse(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verifyNoInteractions(memoryTool, sessionStreamRuntime);
    }

    @Test
    public void testArchiveOne_staleGeneratingRecovered() {
        // mock 数据：孤儿生成之后有已完成的消息
        AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).content("旧记忆").lastMessageId(11L).build();
        when(memoryService.getMemoryByAgentIdAndUserId(AGENT_ID, USER_ID)).thenReturn(memory);
        // mock 方法：孤儿生成收尾后，不再有生成中的消息
        AiSessionMessageDO generatingMessage = buildMessage(20L);
        when(sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(SESSION_IDS,
                AiSessionMessageStatusEnum.GENERATING.getStatus(), 11L)).thenReturn(generatingMessage, (AiSessionMessageDO) null);
        when(sessionStreamRuntime.failStaleMessage(generatingMessage)).thenReturn(true);
        when(sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                AiSessionMessageStatusEnum.SUCCESS.getStatus(), 11L, null, AiAgentMemoryArchiveServiceImpl.BATCH_SIZE))
                .thenReturn(List.of(buildMessage(12L), buildMessage(21L)));
        when(memoryTool.generate(any(), eq(USER_ID), eq("旧记忆"), anyList(), eq(2000))).thenReturn("新记忆");
        when(memoryService.updateMemoryIfUnchanged(memory, "新记忆", 21L)).thenReturn(true);

        // 调用，并断言：水位线越过已收尾的孤儿生成
        assertTrue(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        InOrder inOrder = inOrder(sessionStreamRuntime, snapshotLock);
        inOrder.verify(sessionStreamRuntime).failStaleMessage(generatingMessage);
        inOrder.verify(snapshotLock).lock();
    }

    @Test
    public void testArchiveOne_activeGeneratingBlocks() {
        // mock 方法：生成仍在执行或未超时，安全前缀为空
        mockNewMessages(0L, 12L, List.of());

        // 调用，并断言：不收尾，也不调用模型
        assertFalse(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verify(sessionStreamRuntime).failStaleMessage(argThat(message -> Long.valueOf(12L).equals(message.getId())));
        verifyNoInteractions(memoryTool);
    }

    @Test
    public void testArchiveOne_blankMemory() {
        // mock 方法
        mockNewMessages(0L, null, List.of(buildMessage(12L)));
        when(memoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn(" ");

        // 调用，并断言：模型无输出时不写入，水位线不前进
        assertFalse(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verify(memoryService, never()).createMemoryIfAgentExists(any());
    }

    @Test
    public void testArchiveOne_changedDuringArchive() {
        // mock 方法：归档期间记忆被人工修改或删除
        AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).content("旧记忆").lastMessageId(11L).build();
        when(memoryService.getMemoryByAgentIdAndUserId(AGENT_ID, USER_ID)).thenReturn(memory);
        mockNewMessages(11L, null, List.of(buildMessage(12L)));
        when(memoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn("新记忆");
        when(memoryService.updateMemoryIfUnchanged(memory, "新记忆", 12L)).thenReturn(false);

        // 调用，并断言：放弃本次结果，不重新插入
        assertFalse(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verify(memoryService, never()).createMemoryIfAgentExists(any());
    }

    @Test
    public void testArchiveOne_insertConflict() {
        // mock 方法：其他归档已插入，或 Agent 已删除
        mockNewMessages(0L, null, List.of(buildMessage(12L)));
        when(memoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn("新记忆");
        when(memoryService.createMemoryIfAgentExists(any())).thenReturn(false);

        // 调用，并断言：放弃本次结果
        assertFalse(memoryArchiveService.archiveOne(buildAgent(), USER_ID, 2000));
        verify(memoryService, never()).updateMemoryIfUnchanged(any(), any(), any());
    }

    // ========== mock 方法 ==========

    private void mockNewMessages(Long lastMessageId, Long generatingMessageId, List<AiSessionMessageDO> messages) {
        when(sessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(SESSION_IDS,
                AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId))
                .thenReturn(generatingMessageId != null ? buildMessage(generatingMessageId) : null);
        when(sessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                AiSessionMessageStatusEnum.SUCCESS.getStatus(), lastMessageId, generatingMessageId, AiAgentMemoryArchiveServiceImpl.BATCH_SIZE))
                .thenReturn(messages);
    }

    // ========== 测试数据 ==========

    private static AiAgentDO buildAgent() {
        return new AiAgentDO().setId(AGENT_ID).setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
    }

    private static AiSessionMessageDO buildMessage(Long id) {
        return new AiSessionMessageDO().setId(id).setRole("user").setParts(AiSessionUtils.buildTextParts("消息" + id));
    }

}
