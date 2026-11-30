package cn.iocoder.yudao.module.ai1.service.session;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_MESSAGE_COMPACTING;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_SUB_AGENT_READ_ONLY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import({AiSessionServiceImpl.class, YudaoAiProperties.class})
public class AiSessionServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiSessionServiceImpl sessionService;

    @MockitoSpyBean
    private AiSessionMapper sessionMapper;

    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiSessionMessageService sessionMessageService;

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
                sessionService.getSessionListByUserId(100L, null).stream().map(AiSessionDO::getId).toList());
        assertEquals(Collections.singletonList(rootId),
                sessionService.getSessionPage(new AiSessionPageReqVO()).getList().stream().map(AiSessionDO::getId).toList());
        assertEquals(Collections.singletonList(100L), sessionService.getUserIdListByAgentId(1L));
    }

    private Long insertSubAgentSession(Long userId, Long parentSessionId) {
        AiSessionDO session = new AiSessionDO().setUserId(userId).setAgentId(1L).setTitle("子任务")
                .setPinned(false).setWebSearch(false).setParentSessionId(parentSessionId)
                .setParentMessageId(1L).setParentToolCallId("call_1");
        sessionMapper.insert(session);
        return session.getId();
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
        assertEquals(Arrays.asList(id1, id2), list.stream().map(AiSessionDO::getId).toList());

        // 调用：不传 Agent 时返回本人全部会话
        list = sessionService.getSessionListByUserId(100L, null);
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(id1, id2, id4)),
                new HashSet<>(list.stream().map(AiSessionDO::getId).toList()));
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
                new HashSet<>(list.stream().map(AiSessionDO::getId).toList()));
    }

    @Test
    public void testGetUserIdListByAgentId() {
        // mock 数据
        sessionService.createSessionMy(200L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(100L, new AiSessionCreateMyReqVO().setAgentId(1L));
        sessionService.createSessionMy(300L, new AiSessionCreateMyReqVO().setAgentId(2L));

        // 调用，并断言：去重并按用户编号升序
        assertEquals(Arrays.asList(100L, 200L), sessionService.getUserIdListByAgentId(1L));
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
        assertEquals(Arrays.asList(id3, id2, id1), pageResult.getList().stream().map(AiSessionDO::getId).toList());

        // 调用：按 Agent、用户筛选
        pageResult = sessionService.getSessionPage(new AiSessionPageReqVO().setAgentId(2L).setUserId(100L));
        // 断言
        assertEquals(Collections.singletonList(id2), pageResult.getList().stream().map(AiSessionDO::getId).toList());
    }

}
