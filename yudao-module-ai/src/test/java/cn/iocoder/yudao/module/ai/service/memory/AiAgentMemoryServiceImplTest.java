package cn.iocoder.yudao.module.ai.service.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.memory.AiAgentMemoryMapper;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiAgentMemoryServiceImpl} 的单元测试：覆盖"我的"记忆读写与 Agent 可用性校验、归档（{@link ArchiveTest}）
 *
 * @author 芋道源码
 */
@Import(AiAgentMemoryServiceImpl.class)
public class AiAgentMemoryServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final Long AGENT_ID = 10L;

    @Resource
    private AiAgentMemoryServiceImpl memoryService;

    @Resource
    private AiAgentMemoryMapper memoryMapper;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiSessionService sessionService;
    @MockitoBean
    private AiSessionMessageService sessionMessageService;
    @MockitoBean
    private AiMemoryLockRedisDAO memoryLockRedisDAO;
    @MockitoBean
    private YudaoAiProperties aiProperties;
    @MockitoBean
    private AiMemoryTool memoryTool;
    @MockitoBean
    private AiSessionStreamRuntime sessionStreamRuntime;

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void setUp() {
        // 快照锁直接执行回调
        when(memoryLockRedisDAO.lockSnapshot(any(), any(), any())).thenAnswer(invocation ->
                ((Supplier<Object>) invocation.getArgument(2)).get());
        YudaoAiProperties.Memory memory = new YudaoAiProperties.Memory();
        memory.setMaxLength(20);
        when(aiProperties.getMemory()).thenReturn(memory);
    }

    @Test
    public void testGetMemoryMy_agentNotAccessible() {
        doThrow(exception(AGENT_NOT_ACCESSIBLE, "私有")).when(agentService).validateAgentUsable(AGENT_ID, USER_ID);
        assertServiceException(() -> memoryService.getMemoryMy(USER_ID, AGENT_ID), AGENT_NOT_ACCESSIBLE, "私有");
    }

    @Test
    public void testGetMemoryMy_success() {
        memoryMapper.insert(AiAgentMemoryDO.builder().agentId(AGENT_ID).userId(USER_ID).content("偏好中文").lastMessageId(0L).build());
        memoryMapper.insert(AiAgentMemoryDO.builder().agentId(AGENT_ID).userId(USER_ID + 1).content("他人").lastMessageId(0L).build());

        AiAgentMemoryDO memory = memoryService.getMemoryMy(USER_ID, AGENT_ID);
        assertEquals("偏好中文", memory.getContent());
        verify(agentService).validateAgentUsable(AGENT_ID, USER_ID);
    }

    @Test
    public void testUpdateMemoryMy_insertAndTrim() {
        mockAgent(true);
        // 未超过上限（20）：去首尾空白后保存
        memoryService.updateMemoryMy(USER_ID, new AiAgentMemoryUpdateMyReqVO().setAgentId(AGENT_ID)
                .setContent("  0123456789  "));

        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID);
        assertEquals("0123456789", memory.getContent());
        assertEquals(0L, memory.getLastMessageId());
    }

    @Test
    public void testUpdateMemoryMy_tooLongRejected() {
        mockAgent(true);
        // 超过上限：拒绝而不是静默截断，且不落库
        assertServiceException(() -> memoryService.updateMemoryMy(USER_ID, new AiAgentMemoryUpdateMyReqVO()
                .setAgentId(AGENT_ID).setContent("0123456789012345678901")), MEMORY_CONTENT_TOO_LONG, 20, 22);
        assertNull(memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID));
    }

    @Test
    public void testUpdateMemory_tooLongRejected() {
        AiAgentMemoryDO memory = insertMemory(1L, 100L);
        AiAgentMemoryUpdateReqVO reqVO = new AiAgentMemoryUpdateReqVO();
        reqVO.setId(memory.getId());
        reqVO.setContent("0123456789012345678901");
        assertServiceException(() -> memoryService.updateMemory(reqVO), MEMORY_CONTENT_TOO_LONG, 20, 22);
        assertNotEquals("0123456789012345678901", memoryMapper.selectById(memory.getId()).getContent());
    }

    @Test
    public void testUpdateMemoryMy_update() {
        mockAgent(true);
        memoryMapper.insert(AiAgentMemoryDO.builder().agentId(AGENT_ID).userId(USER_ID).content("旧").lastMessageId(5L).build());

        memoryService.updateMemoryMy(USER_ID, new AiAgentMemoryUpdateMyReqVO().setAgentId(AGENT_ID).setContent("新"));
        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID);
        assertEquals("新", memory.getContent());
        assertEquals(5L, memory.getLastMessageId()); // 水位线不变
    }

    @Test
    public void testUpdateMemoryMy_memoryDisabled() {
        mockAgent(false);
        assertServiceException(() -> memoryService.updateMemoryMy(USER_ID,
                new AiAgentMemoryUpdateMyReqVO().setAgentId(AGENT_ID).setContent("新")), MEMORY_DISABLED);
        assertNull(memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID));
    }

    @Test
    public void testClearMemoryMy_advanceWatermark() {
        memoryMapper.insert(AiAgentMemoryDO.builder().agentId(AGENT_ID).userId(USER_ID).content("旧").lastMessageId(5L).build());
        when(sessionService.getSessionListByAgentIdAndUserId(AGENT_ID, USER_ID))
                .thenReturn(List.of(new AiSessionDO().setId(1L), new AiSessionDO().setId(2L)));
        // 只按 SUCCESS 取最大编号：生成中、失败的消息不会被水位线越过
        when(sessionMessageService.getMaxSessionMessageId(eq(List.of(1L, 2L)),
                eq(AiSessionMessageStatusEnum.SUCCESS.getStatus()))).thenReturn(30L);

        memoryService.clearMemoryMy(USER_ID, AGENT_ID);
        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID);
        assertEquals("", memory.getContent());
        assertEquals(30L, memory.getLastMessageId());
        verify(agentService).validateAgentUsable(AGENT_ID, USER_ID);
    }

    @Test
    public void testClearMemoryMy_noSession() {
        when(sessionService.getSessionListByAgentIdAndUserId(AGENT_ID, USER_ID)).thenReturn(Collections.emptyList());

        memoryService.clearMemoryMy(USER_ID, AGENT_ID);
        AiAgentMemoryDO memory = memoryMapper.selectByAgentIdAndUserId(AGENT_ID, USER_ID);
        assertEquals("", memory.getContent());
        assertEquals(0L, memory.getLastMessageId());
    }

    @Test
    public void testDeleteMemory_notExists() {
        assertServiceException(() -> memoryService.deleteMemory(-1L), MEMORY_NOT_EXISTS);
    }

    @Test
    public void testUpdateMemoryIfUnchanged() {
        AiAgentMemoryDO memory = AiAgentMemoryDO.builder().agentId(AGENT_ID).userId(USER_ID).content("旧").lastMessageId(5L).build();
        memoryMapper.insert(memory);

        // 正文已被人工修改：放弃归档写入
        memoryMapper.updateById(new AiAgentMemoryDO().setId(memory.getId()).setContent("人工修改"));
        assertFalse(memoryService.updateMemoryIfUnchanged(memory, "归档", 9L));
        // 基于最新快照：写入并推进水位线
        AiAgentMemoryDO latest = memoryMapper.selectById(memory.getId());
        assertTrue(memoryService.updateMemoryIfUnchanged(latest, "归档", 9L));
        assertEquals(9L, memoryMapper.selectById(memory.getId()).getLastMessageId());
    }

    @Test
    public void testUpdateMemory_success() {
        AiAgentMemoryDO memory = insertMemory(1L, 100L);

        AiAgentMemoryUpdateReqVO reqVO = new AiAgentMemoryUpdateReqVO();
        reqVO.setId(memory.getId());
        reqVO.setContent("## 用户画像\n- 新内容");
        memoryService.updateMemory(reqVO);
        // 断言：正文更新，水位线不变
        AiAgentMemoryDO result = memoryMapper.selectById(memory.getId());
        assertEquals("## 用户画像\n- 新内容", result.getContent());
        assertEquals(10L, result.getLastMessageId());
    }

    @Test
    public void testUpdateMemory_notExists() {
        AiAgentMemoryUpdateReqVO reqVO = new AiAgentMemoryUpdateReqVO();
        reqVO.setId(-1L);
        reqVO.setContent("内容");
        assertServiceException(() -> memoryService.updateMemory(reqVO), MEMORY_NOT_EXISTS);
    }

    @Test
    public void testDeleteMemoryListByIds_success() {
        AiAgentMemoryDO memory1 = insertMemory(1L, 100L);
        AiAgentMemoryDO memory2 = insertMemory(1L, 200L);
        AiAgentMemoryDO memory3 = insertMemory(2L, 100L);

        memoryService.deleteMemoryListByIds(Arrays.asList(memory1.getId(), memory2.getId()));
        // 断言：逻辑删除后不再可见，同一用户可以重新生成
        assertNull(memoryMapper.selectById(memory1.getId()));
        assertNull(memoryMapper.selectById(memory2.getId()));
        assertNotNull(memoryMapper.selectById(memory3.getId()));
        assertNotNull(insertMemory(1L, 100L).getId());
    }

    @Test
    public void testDeleteMemoryListByIds_notExists() {
        AiAgentMemoryDO memory = insertMemory(1L, 100L);

        assertServiceException(() -> memoryService.deleteMemoryListByIds(Arrays.asList(memory.getId(), memory.getId() + 1000)),
                MEMORY_NOT_EXISTS);
        assertNotNull(memoryMapper.selectById(memory.getId()));
    }

    @Test
    public void testGetMemoryPage() {
        AiAgentMemoryDO memory1 = insertMemory(1L, 100L);
        AiAgentMemoryDO memory2 = insertMemory(1L, 200L);
        AiAgentMemoryDO memory3 = insertMemory(2L, 100L);
        memoryService.deleteMemory(insertMemory(1L, 300L).getId());

        // 不传条件：按编号倒序，不含已删除的记忆
        PageResult<AiAgentMemoryDO> pageResult = memoryService.getMemoryPage(new AiAgentMemoryPageReqVO());
        assertEquals(List.of(memory3.getId(), memory2.getId(), memory1.getId()),
                pageResult.getList().stream().map(AiAgentMemoryDO::getId).toList());

        // 按 Agent、用户筛选
        AiAgentMemoryPageReqVO reqVO = new AiAgentMemoryPageReqVO();
        reqVO.setAgentId(1L);
        reqVO.setUserId(100L);
        pageResult = memoryService.getMemoryPage(reqVO);
        assertEquals(List.of(memory1.getId()), pageResult.getList().stream().map(AiAgentMemoryDO::getId).toList());
    }

    @Test
    public void testGetMemoryByAgentIdAndUserId() {
        AiAgentMemoryDO memory = insertMemory(1L, 100L);
        insertMemory(1L, 200L);

        assertEquals(memory.getId(), memoryService.getMemoryByAgentIdAndUserId(1L, 100L).getId());
        assertNull(memoryService.getMemoryByAgentIdAndUserId(2L, 100L));
    }

    @Test
    public void testGetMemoryByAgentIdAndUserId_duplicate() {
        // 极端并发下同一用户产生了重复记录：不报错，返回其中一条
        insertMemory(1L, 100L);
        insertMemory(1L, 100L);

        assertNotNull(memoryService.getMemoryByAgentIdAndUserId(1L, 100L));
    }

    @Test
    public void testCreateMemoryIfAgentExists() {
        // mock 方法：Agent 1 存在，Agent 2 已删除
        when(agentService.getAgent(1L)).thenReturn(new AiAgentDO().setId(1L).setName("客服"));

        // Agent 已删除时不创建
        assertFalse(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(2L)
                .userId(100L).content("迟到的归档结果").lastMessageId(20L).build()));
        assertNull(memoryMapper.selectByAgentIdAndUserId(2L, 100L));
        // Agent 存在时创建
        assertTrue(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(1L)
                .userId(100L).content("用户偏好").lastMessageId(20L).build()));
        assertEquals("用户偏好", memoryMapper.selectByAgentIdAndUserId(1L, 100L).getContent());
        // 已有未删除的记忆时不重复创建
        assertFalse(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(1L)
                .userId(100L).content("重复归档").lastMessageId(30L).build()));
        assertEquals(1, memoryMapper.selectCount(AiAgentMemoryDO::getAgentId, 1L));
        // 校验与插入持有同一把快照锁，和手动纠正、其他节点的归档互斥，避免重复创建
        verify(memoryLockRedisDAO, times(3)).lockSnapshot(any(), any(), any());
    }

    @Test
    public void testCreateMemoryIfAgentExists_afterDelete() {
        when(agentService.getAgent(1L)).thenReturn(new AiAgentDO().setId(1L).setName("客服"));
        AiAgentMemoryDO old = insertMemory(1L, 100L);
        memoryService.deleteMemory(old.getId());

        // 删除后按历史消息重新生成
        assertTrue(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(1L)
                .userId(100L).content("重建记忆").lastMessageId(5L).build()));
        AiAgentMemoryDO memory = memoryService.getMemoryByAgentIdAndUserId(1L, 100L);
        assertNotEquals(old.getId(), memory.getId());
        assertEquals("重建记忆", memory.getContent());
        assertEquals(5L, memory.getLastMessageId());
        // 旧快照的归档写入不能复活已删除的记录
        assertFalse(memoryService.updateMemoryIfUnchanged(old, "迟到的归档结果", 30L));
        assertNull(memoryService.getMemory(old.getId()));
    }

    @Test
    public void testUpdateMemoryIfUnchanged_staleSnapshot() {
        AiAgentMemoryDO original = insertMemory(1L, 100L);

        // 首次写入成功，按旧快照再次写入失败
        assertTrue(memoryService.updateMemoryIfUnchanged(original, "新记忆", 20L));
        assertFalse(memoryService.updateMemoryIfUnchanged(original, "过期结果", 30L));
        AiAgentMemoryDO memory = memoryMapper.selectById(original.getId());
        assertEquals("新记忆", memory.getContent());
        assertEquals(20L, memory.getLastMessageId());
    }

    @Test
    public void testUpdateMemoryIfUnchanged_edited() {
        // 归档读取后，人工只在末尾加了空格，水位线不变：放弃写入，保留人工修改
        AiAgentMemoryDO original = insertMemory(1L, 100L);
        memoryMapper.updateById(new AiAgentMemoryDO().setId(original.getId()).setContent("## 用户画像\n- 旧内容 "));

        assertFalse(memoryService.updateMemoryIfUnchanged(original, "归档结果", 20L));
        AiAgentMemoryDO memory = memoryMapper.selectById(original.getId());
        assertEquals("## 用户画像\n- 旧内容 ", memory.getContent());
        assertEquals(10L, memory.getLastMessageId());
    }

    @Test
    public void testUpdateMemoryIfUnchanged_caseOnlyEdited() {
        // 归档读取后，人工只改了大小写（不区分大小写的排序规则下数据库比较相等）：锁内按 Java 精确比较，放弃写入
        AiAgentMemoryDO original = AiAgentMemoryDO.builder().agentId(1L).userId(100L)
                .content("Prefers Vue").lastMessageId(10L).build();
        memoryMapper.insert(original);
        memoryMapper.updateById(new AiAgentMemoryDO().setId(original.getId()).setContent("prefers vue"));

        assertFalse(memoryService.updateMemoryIfUnchanged(original, "归档结果", 20L));
        AiAgentMemoryDO memory = memoryMapper.selectById(original.getId());
        assertEquals("prefers vue", memory.getContent());
        assertEquals(10L, memory.getLastMessageId());
        // 校验与写入持有该用户在 Agent 下的快照锁，与用户编辑、清空、管理员修改互斥
        verify(memoryLockRedisDAO).lockSnapshot(eq(1L), eq(100L), any());
    }

    @Test
    public void testUpdateMemory_holdSnapshotLock() {
        AiAgentMemoryDO memory = insertMemory(1L, 100L);

        AiAgentMemoryUpdateReqVO reqVO = new AiAgentMemoryUpdateReqVO();
        reqVO.setId(memory.getId());
        reqVO.setContent("管理员修改");
        memoryService.updateMemory(reqVO);
        // 断言：管理员修改与归档写入持有同一把快照锁
        assertEquals("管理员修改", memoryMapper.selectById(memory.getId()).getContent());
        verify(memoryLockRedisDAO).lockSnapshot(eq(1L), eq(100L), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testCreateMemoryIfAgentExists_lockAgentInTransaction() {
        // mock 快照锁：执行回调后断言事务已提交，即释放快照锁之前提交，其他节点拿到锁时能读到新记忆
        // 使用 doAnswer：when(...) 重新设置时会先调用 setUp 中的 stub，回调参数为 null
        doAnswer(invocation -> {
            Object result = ((Supplier<Object>) invocation.getArgument(2)).get();
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return result;
        }).when(memoryLockRedisDAO).lockSnapshot(eq(1L), eq(100L), any());
        // mock 方法：在事务中读取 Agent
        when(agentService.getAgent(1L)).thenAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            return new AiAgentDO().setId(1L).setName("客服");
        });

        assertTrue(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(1L)
                .userId(100L).content("用户偏好").lastMessageId(20L).build()));
        assertEquals("用户偏好", memoryMapper.selectByAgentIdAndUserId(1L, 100L).getContent());
        verify(agentService).getAgent(1L);
    }

    @Test
    public void testCreateMemoryIfAgentExists_agentDeleted() {
        // mock 方法：Agent 已删除，读不到 Agent
        when(agentService.getAgent(1L)).thenReturn(null);

        assertFalse(memoryService.createMemoryIfAgentExists(AiAgentMemoryDO.builder().agentId(1L)
                .userId(100L).content("迟到的归档结果").lastMessageId(20L).build()));
        assertNull(memoryMapper.selectByAgentIdAndUserId(1L, 100L));
    }

    private AiAgentMemoryDO insertMemory(Long agentId, Long userId) {
        AiAgentMemoryDO memory = AiAgentMemoryDO.builder().agentId(agentId).userId(userId)
                .content("## 用户画像\n- 旧内容").lastMessageId(10L).build();
        memoryMapper.insert(memory);
        return memory;
    }

    private void mockAgent(boolean memoryEnabled) {
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID))
                .thenReturn(new AiAgentDO().setId(AGENT_ID).setMemoryEnabled(memoryEnabled));
    }

    // ========== 归档 ==========

    /**
     * 归档的单元测试：不依赖数据库，Service 与归档锁、快照锁都使用 Mockito 的 mock、spy
     */
    @Nested
    class ArchiveTest {

        private static final Long TENANT_ID = 1L;
        private static final Long ARCHIVE_AGENT_ID = 1L;
        private static final Long ARCHIVE_USER_ID = 100L;
        private static final List<Long> SESSION_IDS = List.of(10L, 11L);

        /**
         * 被测对象：spy，归档写入（createMemoryIfAgentExists、updateMemoryIfUnchanged）按用例打桩
         */
        private AiAgentMemoryServiceImpl archiveService;

        private AiMemoryLockRedisDAO archiveLockRedisDAO;
        private RedissonClient redissonClient;
        private RLock archiveLock;
        private RLock snapshotLock;

        private AiAgentMemoryMapper archiveMemoryMapper;
        private AiAgentService archiveAgentService;
        private AiSessionService archiveSessionService;
        private AiSessionMessageService archiveSessionMessageService;
        private AiMemoryTool archiveMemoryTool;
        private AiSessionStreamRuntime archiveSessionStreamRuntime;

        @BeforeEach
        public void before() {
            TenantContextHolder.setTenantId(TENANT_ID);
            // mock 依赖
            redissonClient = mock(RedissonClient.class);
            archiveLock = mock(RLock.class);
            snapshotLock = mock(RLock.class);
            archiveMemoryMapper = mock(AiAgentMemoryMapper.class);
            archiveAgentService = mock(AiAgentService.class);
            archiveSessionService = mock(AiSessionService.class);
            archiveSessionMessageService = mock(AiSessionMessageService.class);
            archiveMemoryTool = mock(AiMemoryTool.class);
            archiveSessionStreamRuntime = mock(AiSessionStreamRuntime.class);
            // mock 归档锁、快照锁
            archiveLockRedisDAO = spy(new AiMemoryLockRedisDAO());
            ReflectionTestUtils.setField(archiveLockRedisDAO, "redissonClient", redissonClient);
            when(redissonClient.getLock("ai:memory:archive-lock:" + TENANT_ID)).thenReturn(archiveLock);
            when(archiveLock.tryLock()).thenReturn(true);
            when(archiveLock.isHeldByCurrentThread()).thenReturn(true);
            when(redissonClient.getLock("ai:memory:snapshot-lock:" + ARCHIVE_AGENT_ID + ":" + ARCHIVE_USER_ID)).thenReturn(snapshotLock);
            when(archiveSessionService.getSessionListByAgentIdAndUserId(ARCHIVE_AGENT_ID, ARCHIVE_USER_ID)).thenReturn(List.of(
                    new AiSessionDO().setId(10L), new AiSessionDO().setId(11L)));
            // 被测对象
            archiveService = spy(new AiAgentMemoryServiceImpl());
            ReflectionTestUtils.setField(archiveService, "memoryMapper", archiveMemoryMapper);
            ReflectionTestUtils.setField(archiveService, "agentService", archiveAgentService);
            ReflectionTestUtils.setField(archiveService, "sessionService", archiveSessionService);
            ReflectionTestUtils.setField(archiveService, "sessionMessageService", archiveSessionMessageService);
            ReflectionTestUtils.setField(archiveService, "memoryTool", archiveMemoryTool);
            ReflectionTestUtils.setField(archiveService, "sessionStreamRuntime", archiveSessionStreamRuntime);
            ReflectionTestUtils.setField(archiveService, "memoryLockRedisDAO", archiveLockRedisDAO);
            ReflectionTestUtils.setField(archiveService, "aiProperties", new YudaoAiProperties());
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
            assertEquals(0, archiveService.archiveMemory());
            verifyNoInteractions(archiveAgentService, archiveMemoryTool);
            verify(archiveLock, never()).unlock();
        }

        @Test
        public void testArchive_lockNotHeld() {
            // mock 方法：归档结束时锁已不属于当前线程
            when(archiveAgentService.getAgentListByMemoryEnabled()).thenReturn(List.of());
            when(archiveLock.isHeldByCurrentThread()).thenReturn(false);

            // 调用，并断言：不释放其他线程持有的锁
            assertEquals(0, archiveService.archiveMemory());
            verify(archiveLock, never()).unlock();
        }

        @Test
        public void testArchive_onlyMemoryEnabled() {
            // mock 方法：只遍历开启记忆的 Agent（由 Service 过滤）
            AiAgentDO agent = buildAgent();
            when(archiveAgentService.getAgentListByMemoryEnabled()).thenReturn(List.of(agent));
            when(archiveSessionService.getUserIdListByAgentId(ARCHIVE_AGENT_ID)).thenReturn(List.of(ARCHIVE_USER_ID));
            mockNewMessages(0L, null, List.of(buildMessage(12L), buildMessage(13L)));
            when(archiveMemoryTool.generate(eq(agent), eq(ARCHIVE_USER_ID), isNull(), anyList(), eq(2000))).thenReturn("## 用户画像\n- 程序员");
            doReturn(true).when(archiveService).createMemoryIfAgentExists(any());

            // 调用
            int count = archiveService.archiveMemory();
            // 断言：首次归档插入，水位线为本批最后一条
            assertEquals(1, count);
            verify(archiveSessionService, never()).getUserIdListByAgentId(2L);
            verify(archiveSessionService, never()).getUserIdListByAgentId(3L);
            verify(archiveService).createMemoryIfAgentExists(argThat(memory -> ARCHIVE_AGENT_ID.equals(memory.getAgentId())
                    && ARCHIVE_USER_ID.equals(memory.getUserId()) && "## 用户画像\n- 程序员".equals(memory.getContent())
                    && Long.valueOf(13L).equals(memory.getLastMessageId())));
            verify(archiveLock).unlock();
        }

        @Test
        public void testArchive_userFailedNotAffectOthers() {
            // mock 方法：第一个用户生成失败，第二个用户无新消息
            when(archiveAgentService.getAgentListByMemoryEnabled()).thenReturn(List.of(buildAgent()));
            when(archiveSessionService.getUserIdListByAgentId(ARCHIVE_AGENT_ID)).thenReturn(List.of(ARCHIVE_USER_ID, 200L));
            mockNewMessages(0L, null, List.of(buildMessage(12L)));
            when(archiveMemoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenThrow(new IllegalStateException("模型超时"));
            when(redissonClient.getLock("ai:memory:snapshot-lock:" + ARCHIVE_AGENT_ID + ":200")).thenReturn(snapshotLock);

            // 调用
            int count = archiveService.archiveMemory();
            // 断言：不推进水位线，下次重试
            assertEquals(0, count);
            verify(archiveService).getMemoryByAgentIdAndUserId(ARCHIVE_AGENT_ID, 200L);
            verify(archiveService, never()).createMemoryIfAgentExists(any());
            verify(archiveService, never()).updateMemoryIfUnchanged(any(), any(), any());
            verify(archiveLock).unlock();
        }

        @Test
        public void testArchiveOne_safePrefix() {
            // mock 方法：水位线之后有生成中的消息，只读取它之前的已完成消息
            AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).agentId(ARCHIVE_AGENT_ID).userId(ARCHIVE_USER_ID)
                    .content("旧记忆").lastMessageId(11L).build();
            when(archiveMemoryMapper.selectByAgentIdAndUserId(ARCHIVE_AGENT_ID, ARCHIVE_USER_ID)).thenReturn(memory);
            mockNewMessages(11L, 20L, List.of(buildMessage(12L), buildMessage(13L)));
            when(archiveMemoryTool.generate(any(), eq(ARCHIVE_USER_ID), eq("旧记忆"), anyList(), eq(2000))).thenReturn("新记忆");
            doReturn(true).when(archiveService).updateMemoryIfUnchanged(memory, "新记忆", 13L);

            // 调用，并断言
            assertTrue(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            // 断言：孤儿收尾在快照锁外，持有快照锁读取，模型在锁外调用
            InOrder inOrder = inOrder(archiveSessionStreamRuntime, snapshotLock, archiveSessionMessageService, archiveMemoryTool);
            inOrder.verify(archiveSessionStreamRuntime).failStaleMessage(argThat(message -> Long.valueOf(20L).equals(message.getId())));
            inOrder.verify(snapshotLock).lock();
            inOrder.verify(archiveSessionMessageService).getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                    AiSessionMessageStatusEnum.SUCCESS.getStatus(), 11L, 20L, AiAgentMemoryServiceImpl.ARCHIVE_BATCH_SIZE);
            inOrder.verify(snapshotLock).unlock();
            inOrder.verify(archiveMemoryTool).generate(any(), any(), any(), anyList(), anyInt());
        }

        @Test
        public void testArchiveOne_snapshotReadFailed() {
            // mock 方法：持有快照锁读取新消息时失败
            when(archiveSessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                    AiSessionMessageStatusEnum.SUCCESS.getStatus(), 0L, null, AiAgentMemoryServiceImpl.ARCHIVE_BATCH_SIZE))
                    .thenThrow(new IllegalStateException("数据库超时"));

            // 调用，并断言：异常抛出，快照锁仍释放
            assertThrows(IllegalStateException.class, () -> archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verify(snapshotLock).lock();
            verify(snapshotLock).unlock();
            verifyNoInteractions(archiveMemoryTool);
        }

        @Test
        public void testArchiveOne_noNewMessages() {
            // mock 方法
            mockNewMessages(0L, null, List.of());

            // 调用，并断言
            assertFalse(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verifyNoInteractions(archiveMemoryTool, archiveSessionStreamRuntime);
        }

        @Test
        public void testArchiveOne_staleGeneratingRecovered() {
            // mock 数据：孤儿生成之后有已完成的消息
            AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).content("旧记忆").lastMessageId(11L).build();
            when(archiveMemoryMapper.selectByAgentIdAndUserId(ARCHIVE_AGENT_ID, ARCHIVE_USER_ID)).thenReturn(memory);
            // mock 方法：孤儿生成收尾后，不再有生成中的消息
            AiSessionMessageDO generatingMessage = buildMessage(20L);
            when(archiveSessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(SESSION_IDS,
                    AiSessionMessageStatusEnum.GENERATING.getStatus(), 11L)).thenReturn(generatingMessage, (AiSessionMessageDO) null);
            when(archiveSessionStreamRuntime.failStaleMessage(generatingMessage)).thenReturn(true);
            when(archiveSessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                    AiSessionMessageStatusEnum.SUCCESS.getStatus(), 11L, null, AiAgentMemoryServiceImpl.ARCHIVE_BATCH_SIZE))
                    .thenReturn(List.of(buildMessage(12L), buildMessage(21L)));
            when(archiveMemoryTool.generate(any(), eq(ARCHIVE_USER_ID), eq("旧记忆"), anyList(), eq(2000))).thenReturn("新记忆");
            doReturn(true).when(archiveService).updateMemoryIfUnchanged(memory, "新记忆", 21L);

            // 调用，并断言：水位线越过已收尾的孤儿生成
            assertTrue(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            InOrder inOrder = inOrder(archiveSessionStreamRuntime, snapshotLock);
            inOrder.verify(archiveSessionStreamRuntime).failStaleMessage(generatingMessage);
            inOrder.verify(snapshotLock).lock();
        }

        @Test
        public void testArchiveOne_activeGeneratingBlocks() {
            // mock 方法：生成仍在执行或未超时，安全前缀为空
            mockNewMessages(0L, 12L, List.of());

            // 调用，并断言：不收尾，也不调用模型
            assertFalse(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verify(archiveSessionStreamRuntime).failStaleMessage(argThat(message -> Long.valueOf(12L).equals(message.getId())));
            verifyNoInteractions(archiveMemoryTool);
        }

        @Test
        public void testArchiveOne_blankMemory() {
            // mock 方法
            mockNewMessages(0L, null, List.of(buildMessage(12L)));
            when(archiveMemoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn(" ");

            // 调用，并断言：模型无输出时不写入，水位线不前进
            assertFalse(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verify(archiveService, never()).createMemoryIfAgentExists(any());
        }

        @Test
        public void testArchiveOne_changedDuringArchive() {
            // mock 方法：归档期间记忆被人工修改或删除
            AiAgentMemoryDO memory = AiAgentMemoryDO.builder().id(1L).content("旧记忆").lastMessageId(11L).build();
            when(archiveMemoryMapper.selectByAgentIdAndUserId(ARCHIVE_AGENT_ID, ARCHIVE_USER_ID)).thenReturn(memory);
            mockNewMessages(11L, null, List.of(buildMessage(12L)));
            when(archiveMemoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn("新记忆");
            doReturn(false).when(archiveService).updateMemoryIfUnchanged(memory, "新记忆", 12L);

            // 调用，并断言：放弃本次结果，不重新插入
            assertFalse(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verify(archiveService, never()).createMemoryIfAgentExists(any());
        }

        @Test
        public void testArchiveOne_insertConflict() {
            // mock 方法：其他归档已插入，或 Agent 已删除
            mockNewMessages(0L, null, List.of(buildMessage(12L)));
            when(archiveMemoryTool.generate(any(), any(), any(), anyList(), anyInt())).thenReturn("新记忆");
            doReturn(false).when(archiveService).createMemoryIfAgentExists(any());

            // 调用，并断言：放弃本次结果
            assertFalse(archiveService.archiveOne(buildAgent(), ARCHIVE_USER_ID, 2000));
            verify(archiveService, never()).updateMemoryIfUnchanged(any(), any(), any());
        }

        // ========== mock 方法 ==========

        private void mockNewMessages(Long lastMessageId, Long generatingMessageId, List<AiSessionMessageDO> messages) {
            when(archiveSessionMessageService.getFirstSessionMessageBySessionIdsAndStatusAndIdGt(SESSION_IDS,
                    AiSessionMessageStatusEnum.GENERATING.getStatus(), lastMessageId))
                    .thenReturn(generatingMessageId != null ? buildMessage(generatingMessageId) : null);
            when(archiveSessionMessageService.getSessionMessageListBySessionIdsAndStatusAndIdBetween(SESSION_IDS,
                    AiSessionMessageStatusEnum.SUCCESS.getStatus(), lastMessageId, generatingMessageId, AiAgentMemoryServiceImpl.ARCHIVE_BATCH_SIZE))
                    .thenReturn(messages);
        }

        // ========== 测试数据 ==========

        private AiAgentDO buildAgent() {
            return new AiAgentDO().setId(ARCHIVE_AGENT_ID).setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
        }

        private AiSessionMessageDO buildMessage(Long id) {
            return new AiSessionMessageDO().setId(id).setRole("user").setParts(AiSessionUtils.buildTextParts("消息" + id));
        }

    }

}
