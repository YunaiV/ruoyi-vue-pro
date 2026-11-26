package cn.iocoder.yudao.module.ai.service.memory;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.agent.memory.vo.AiAgentMemoryUpdateMyReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.memory.AiAgentMemoryDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.memory.AiAgentMemoryMapper;
import cn.iocoder.yudao.module.ai.dal.redis.memory.AiMemoryLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
 * {@link AiAgentMemoryServiceImpl} 的单元测试：覆盖"我的"记忆读写与 Agent 可用性校验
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

}
