package cn.iocoder.yudao.module.im.service.group;

import cn.hutool.core.collection.ListUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.im.controller.admin.group.vo.member.ImGroupMemberUpdateReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.group.ImGroupMemberDO;
import cn.iocoder.yudao.module.im.dal.mysql.group.ImGroupMemberMapper;
import cn.iocoder.yudao.module.im.enums.group.ImGroupMemberRoleEnum;
import cn.iocoder.yudao.module.im.service.message.ImGroupMessageService;
import cn.iocoder.yudao.module.im.service.message.dto.ImGroupMessageSendDTO;
import cn.iocoder.yudao.module.im.service.websocket.ImWebSocketService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.GROUP_MEMBER_NOT_IN_GROUP;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link ImGroupMemberServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ImGroupMemberServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ImGroupMemberServiceImpl groupMemberService;

    @Mock
    private ImGroupMemberMapper groupMemberMapper;
    @Mock
    private ImWebSocketService webSocketService;
    @Mock
    private ImGroupMessageService groupMessageService;

    @Test
    public void testAddGroupMember_newInsert() {
        // 准备：成员记录不存在
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(null);

        // 调用
        ImGroupMemberDO result = groupMemberService.addGroupMember(10L, 1L);
        // 断言：执行了 insert，返回记录的 status 为 ENABLE
        assertNotNull(result);
        assertEquals(10L, result.getGroupId());
        assertEquals(1L, result.getUserId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), result.getStatus());
        assertNotNull(result.getJoinTime());
        verify(groupMemberMapper).insert(any(ImGroupMemberDO.class));
    }

    @Test
    public void testAddGroupMember_existingEnabledReturns() {
        // 准备：已存在且 ENABLE，只返回已有记录，不做其它操作
        ImGroupMemberDO exists = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(exists);

        ImGroupMemberDO result = groupMemberService.addGroupMember(10L, 1L);

        assertEquals(50L, result.getId());
        verify(groupMemberMapper, never()).insert(any(ImGroupMemberDO.class));
        verify(groupMemberMapper, never()).updateById(any(ImGroupMemberDO.class));
    }

    @Test
    public void testAddGroupMember_existingDisabledRecovers() {
        // mock 方法（已存在且 DISABLE，应重置为 ENABLE 并重置 role 为 MEMBER）
        ImGroupMemberDO exists = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.DISABLE.getStatus())
                .role(ImGroupMemberRoleEnum.ADMIN.getRole()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(exists);

        // 调用
        ImGroupMemberDO result = groupMemberService.addGroupMember(10L, 1L);
        // 断言
        verify(groupMemberMapper).updateForRejoinById(eq(50L), eq(CommonStatusEnum.ENABLE.getStatus()),
                any(), eq(ImGroupMemberRoleEnum.NORMAL.getRole()), isNull(), isNull());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), result.getStatus());
        assertEquals(ImGroupMemberRoleEnum.NORMAL.getRole(), result.getRole());
        assertNull(result.getQuitTime());
        assertNull(result.getMuteEndTime());
    }

    @Test
    public void testAddGroupMember_duplicateKeyFallsBackToSelect() {
        // 准备：第一次 select 返回 null，insert 抛 DuplicateKey，再次 select 返回已插入记录
        ImGroupMemberDO inserted = ImGroupMemberDO.builder().id(80L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(null).thenReturn(inserted);
        when(groupMemberMapper.insert(any(ImGroupMemberDO.class)))
                .thenThrow(new DuplicateKeyException("concurrent insert"));

        // 调用：冲突后降级 select
        ImGroupMemberDO result = groupMemberService.addGroupMember(10L, 1L);
        // 断言
        assertNotNull(result);
        assertEquals(80L, result.getId());
    }

    @Test
    public void testAddGroupMemberList_mixedInsertAndUpdate() {
        // mock 方法（用户 2 不存在，新增；用户 3 已存在且 DISABLE，恢复；用户 4 已存在且 ENABLE，跳过）
        ImGroupMemberDO exist3 = ImGroupMemberDO.builder().id(30L).groupId(10L).userId(3L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build();
        ImGroupMemberDO exist4 = ImGroupMemberDO.builder().id(40L).groupId(10L).userId(4L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectListByGroupIdAndUserIds(eq(10L), anyCollection()))
                .thenReturn(ListUtil.of(exist3, exist4));

        // 调用
        groupMemberService.addGroupMemberList(10L, ListUtil.of(2L, 3L, 4L));
        // 断言：updates 只有用户 3；inserts 只有用户 2
        verify(groupMemberMapper).updateForRejoinById(eq(30L), eq(CommonStatusEnum.ENABLE.getStatus()),
                any(), eq(ImGroupMemberRoleEnum.NORMAL.getRole()), isNull(), isNull());
        verify(groupMemberMapper).insertBatch(argThat((List<ImGroupMemberDO> list) ->
                list.size() == 1 && list.get(0).getUserId().equals(2L)));
    }

    @Test
    public void testAddGroupMemberList_allExisting_onlyUpdates() {
        // mock 方法（传入的 2 个用户都已有记录且 DISABLE → 只做 update，不做 insert）
        List<ImGroupMemberDO> existing = ListUtil.of(
                ImGroupMemberDO.builder().id(1L).groupId(10L).userId(2L)
                        .status(CommonStatusEnum.DISABLE.getStatus()).build(),
                ImGroupMemberDO.builder().id(2L).groupId(10L).userId(3L)
                        .status(CommonStatusEnum.DISABLE.getStatus()).build()
        );
        when(groupMemberMapper.selectListByGroupIdAndUserIds(eq(10L), anyCollection()))
                .thenReturn(existing);

        // 调用
        groupMemberService.addGroupMemberList(10L, ListUtil.of(2L, 3L));
        // 断言
        verify(groupMemberMapper, times(2)).updateForRejoinById(anyLong(), eq(CommonStatusEnum.ENABLE.getStatus()),
                any(), eq(ImGroupMemberRoleEnum.NORMAL.getRole()), isNull(), isNull());
        verify(groupMemberMapper, never()).insertBatch(anyList());
    }

    @Test
    public void testAddGroupMemberList_allNew_onlyInserts() {
        // mock 方法（都不存在 → 只做 insert）
        when(groupMemberMapper.selectListByGroupIdAndUserIds(eq(10L), anyCollection()))
                .thenReturn(ListUtil.of());

        // 调用
        groupMemberService.addGroupMemberList(10L, ListUtil.of(2L, 3L));
        // 断言
        verify(groupMemberMapper, never()).updateForRejoinById(anyLong(), anyInt(), any(), anyInt(), any(), any());
        verify(groupMemberMapper).insertBatch(anyList());
    }

    @Test
    public void testAddGroupMemberList_allExistingEnabled_nothingHappens() {
        // mock 方法（都已存在且 ENABLE → 既不 update 也不 insert）
        List<ImGroupMemberDO> existing = ListUtil.of(
                ImGroupMemberDO.builder().id(1L).groupId(10L).userId(2L)
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()
        );
        when(groupMemberMapper.selectListByGroupIdAndUserIds(eq(10L), anyCollection()))
                .thenReturn(existing);

        // 调用
        groupMemberService.addGroupMemberList(10L, ListUtil.of(2L));
        // 断言
        verify(groupMemberMapper, never()).updateForRejoinById(anyLong(), anyInt(), any(), anyInt(), any(), any());
        verify(groupMemberMapper, never()).insertBatch(anyList());
    }

    @Test
    public void testAddGroupMemberList_batchInsertDuplicateFallback() {
        // mock 方法（两个新增成员，批量插入失败时降级为逐个 addGroupMember）
        when(groupMemberMapper.selectListByGroupIdAndUserIds(eq(10L), anyCollection()))
                .thenReturn(ListUtil.of());
        doThrow(new DuplicateKeyException("concurrent batch insert"))
                .when(groupMemberMapper).insertBatch(anyList());
        // mock 方法（addGroupMember 单条兜底逻辑）
        when(groupMemberMapper.selectByGroupIdAndUserId(eq(10L), anyLong())).thenReturn(null);

        // 调用
        groupMemberService.addGroupMemberList(10L, ListUtil.of(2L, 3L));
        // 断言：降级为逐条调用 insert
        verify(groupMemberMapper, times(2)).insert(any(ImGroupMemberDO.class));
    }

    @Test
    public void testAddGroupMember_evictUserIdsCache() {
        // 调用，并断言：不传角色的重载
        assertUserIdsCacheEvicted(service -> service.addGroupMember(10L, 2L));
    }

    @Test
    public void testAddGroupMember_withRole_evictUserIdsCache() {
        // 调用，并断言：传角色的重载
        assertUserIdsCacheEvicted(service -> service.addGroupMember(10L, 2L, ImGroupMemberRoleEnum.ADMIN.getRole()));
    }

    @Test
    public void testAddGroupMemberList_evictUserIdsCache() {
        // 调用，并断言：不传加入来源的批量重载
        assertUserIdsCacheEvicted(service -> service.addGroupMemberList(10L, ListUtil.of(2L)));
    }

    /**
     * 断言群 10 添加用户 2 后，只失效该群的成员编号缓存
     *
     * 缓存注解依赖 Spring 代理，所以从容器中获取 Service，不使用 {@link #groupMemberService}
     *
     * @param addAction 添加成员的操作
     */
    private void assertUserIdsCacheEvicted(Consumer<ImGroupMemberService> addAction) {
        // mock 方法（群 10 首次查询只有用户 1，再次查询才有用户 2）
        ImGroupMemberDO member1 = ImGroupMemberDO.builder().groupId(10L).userId(1L).build();
        ImGroupMemberDO member2 = ImGroupMemberDO.builder().groupId(10L).userId(2L).build();
        when(groupMemberMapper.selectListByGroupIdAndStatus(10L, CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(member1)).thenReturn(ListUtil.of(member1, member2));
        // mock 方法（群 20 作为不应失效的对照）
        ImGroupMemberDO otherMember = ImGroupMemberDO.builder().groupId(20L).userId(3L).build();
        when(groupMemberMapper.selectListByGroupIdAndStatus(20L, CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(ListUtil.of(otherMember));

        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(CacheConfiguration.class);
            context.registerBean(ImGroupMemberMapper.class, () -> groupMemberMapper);
            context.registerBean(ImGroupMemberServiceImpl.class);
            context.refresh();
            ImGroupMemberService service = context.getBean(ImGroupMemberService.class);

            // 调用，并断言：预热缓存，第二次查询命中缓存
            assertEquals(ListUtil.of(1L), service.getActiveGroupMemberUserIdsByGroupId(10L));
            assertEquals(ListUtil.of(1L), service.getActiveGroupMemberUserIdsByGroupId(10L));
            assertEquals(ListUtil.of(3L), service.getActiveGroupMemberUserIdsByGroupId(20L));

            // 调用：添加成员
            addAction.accept(service);
            // 断言：群 10 重新查询到新成员
            assertEquals(ListUtil.of(1L, 2L), service.getActiveGroupMemberUserIdsByGroupId(10L));
            // 断言：群 20 仍命中缓存，只查询过一次
            assertEquals(ListUtil.of(3L), service.getActiveGroupMemberUserIdsByGroupId(20L));
            verify(groupMemberMapper).selectListByGroupIdAndStatus(20L, CommonStatusEnum.ENABLE.getStatus());
        }
    }

    @Configuration
    @EnableCaching
    public static class CacheConfiguration {

        @Bean
        public CacheManager cacheManager() {
            return new ConcurrentMapCacheManager();
        }

    }

    @Test
    public void testValidateMemberInGroup_notInGroup() {
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> groupMemberService.validateMemberInGroup(10L, 1L));
        assertEquals(GROUP_MEMBER_NOT_IN_GROUP.getCode(), exception.getCode());
    }

    @Test
    public void testValidateMemberInGroup_disabledEqualsNotInGroup() {
        ImGroupMemberDO member = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.DISABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(member);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> groupMemberService.validateMemberInGroup(10L, 1L));
        assertEquals(GROUP_MEMBER_NOT_IN_GROUP.getCode(), exception.getCode());
    }

    @Test
    public void testValidateMemberInGroup_success() {
        ImGroupMemberDO member = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(member);

        ImGroupMemberDO result = groupMemberService.validateMemberInGroup(10L, 1L);
        assertEquals(50L, result.getId());
    }

    @Test
    public void testUpdateGroupMember_success() {
        // mock 方法（成员存在）
        ImGroupMemberDO member = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(member);

        // 准备参数
        ImGroupMemberUpdateReqVO reqVO = new ImGroupMemberUpdateReqVO()
                .setGroupId(10L).setSilent(true).setDisplayUserName("昵称");

        // 调用
        groupMemberService.updateGroupMember(1L, reqVO);
        // 断言
        ArgumentCaptor<ImGroupMemberDO> captor = ArgumentCaptor.forClass(ImGroupMemberDO.class);
        verify(groupMemberMapper).updateById(captor.capture());
        assertEquals(50L, captor.getValue().getId());
        assertTrue(captor.getValue().getSilent());
        // 断言：公开字段昵称变化 → 全员在线同步 GROUP_MEMBER_NICKNAME_UPDATE
        verify(groupMessageService).sendGroupMessage(eq(1L), any(ImGroupMessageSendDTO.class));
        // 断言：个人字段 silent 变化 → 仅自己多端同步 GROUP_MEMBER_SETTING_UPDATE
        verify(groupMessageService).sendGroupMessage(eq(1L), eq(ListUtil.of(1L)),
                any(ImGroupMessageSendDTO.class));
    }

    @Test
    public void testUpdateGroupMemberQuit_success() {
        // mock 方法（有效成员）
        ImGroupMemberDO member = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(member);

        // 调用
        groupMemberService.updateGroupMemberQuit(10L, 1L);
        // 断言：按编号更新为已退出，并记录退出时间
        ArgumentCaptor<ImGroupMemberDO> captor = ArgumentCaptor.forClass(ImGroupMemberDO.class);
        verify(groupMemberMapper).updateById(captor.capture());
        assertEquals(50L, captor.getValue().getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), captor.getValue().getStatus());
        assertNotNull(captor.getValue().getQuitTime());
    }

    @Test
    public void testUpdateGroupMemberQuit_notInGroup() {
        // mock 方法（不是群成员）
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(null);

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class,
                () -> groupMemberService.updateGroupMemberQuit(10L, 1L));
        // 断言
        assertEquals(GROUP_MEMBER_NOT_IN_GROUP.getCode(), exception.getCode());
        // 断言：不更新成员
        verify(groupMemberMapper, never()).updateById(any(ImGroupMemberDO.class));
    }

    @Test
    public void testUpdateGroupMemberListQuitByGroupIdAndUserIds() {
        // 准备参数
        List<Long> userIds = ListUtil.of(2L, 3L);

        // 调用
        groupMemberService.updateGroupMemberListQuitByGroupIdAndUserIds(10L, userIds);
        // 断言：只把这批用户中的有效成员更新为已退出，并记录退出时间
        ArgumentCaptor<ImGroupMemberDO> captor = ArgumentCaptor.forClass(ImGroupMemberDO.class);
        verify(groupMemberMapper).updateListByGroupIdAndUserIdsAndStatus(eq(10L), eq(userIds),
                eq(CommonStatusEnum.ENABLE.getStatus()), captor.capture());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), captor.getValue().getStatus());
        assertNotNull(captor.getValue().getQuitTime());
    }

    @Test
    public void testUpdateGroupMemberListQuitByGroupId() {
        // 调用
        groupMemberService.updateGroupMemberListQuitByGroupId(10L);
        // 断言：把群内全部有效成员更新为已退出，并记录退出时间
        ArgumentCaptor<ImGroupMemberDO> captor = ArgumentCaptor.forClass(ImGroupMemberDO.class);
        verify(groupMemberMapper).updateListByGroupIdAndStatus(eq(10L),
                eq(CommonStatusEnum.ENABLE.getStatus()), captor.capture());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), captor.getValue().getStatus());
        assertNotNull(captor.getValue().getQuitTime());
    }

    @Test
    public void testUpdateGroupMemberMuteEndTime_cancel() {
        // mock 方法（有效成员）
        ImGroupMemberDO member = ImGroupMemberDO.builder().id(50L).groupId(10L).userId(1L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(groupMemberMapper.selectByGroupIdAndUserId(10L, 1L)).thenReturn(member);

        // 调用：到期时间传 null 表示取消禁言
        groupMemberService.updateGroupMemberMuteEndTime(10L, 1L, null);
        // 断言：走显式置空的更新，不走会跳过 null 的 updateById
        verify(groupMemberMapper).updateMuteEndTimeToNullById(50L);
        verify(groupMemberMapper, never()).updateById(any(ImGroupMemberDO.class));
    }

    @Test
    public void testGetActiveGroupMemberUserIdsByGroupId_extractsUserIds() {
        // 准备：3 个 ENABLE 成员
        List<ImGroupMemberDO> members = ListUtil.of(
                ImGroupMemberDO.builder().groupId(10L).userId(1L)
                        .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                ImGroupMemberDO.builder().groupId(10L).userId(2L)
                        .status(CommonStatusEnum.ENABLE.getStatus()).build(),
                ImGroupMemberDO.builder().groupId(10L).userId(3L)
                        .status(CommonStatusEnum.ENABLE.getStatus()).build()
        );
        when(groupMemberMapper.selectListByGroupIdAndStatus(
                10L, CommonStatusEnum.ENABLE.getStatus())).thenReturn(members);

        // 调用
        List<Long> userIds = groupMemberService.getActiveGroupMemberUserIdsByGroupId(10L);
        // 断言：只返回 userId、顺序保留
        assertEquals(ListUtil.of(1L, 2L, 3L), userIds);
    }

    @Test
    public void testGetActiveGroupMemberUserIdsByGroupId_emptyList() {
        when(groupMemberMapper.selectListByGroupIdAndStatus(
                10L, CommonStatusEnum.ENABLE.getStatus())).thenReturn(ListUtil.of());

        List<Long> userIds = groupMemberService.getActiveGroupMemberUserIdsByGroupId(10L);

        assertTrue(userIds.isEmpty());
    }

    @Test
    public void testGetGroupMemberListByOwnerAndAdmin_passesRoles() {
        List<Integer> roles = ListUtil.of(ImGroupMemberRoleEnum.OWNER.getRole(), ImGroupMemberRoleEnum.ADMIN.getRole());
        List<ImGroupMemberDO> members = ListUtil.of(ImGroupMemberDO.builder().groupId(10L).userId(1L).build());
        when(groupMemberMapper.selectListByGroupIdAndStatusAndRoles(10L, CommonStatusEnum.ENABLE.getStatus(), roles))
                .thenReturn(members);

        List<ImGroupMemberDO> result = groupMemberService.getGroupMemberListByOwnerAndAdmin(10L);

        assertEquals(members, result);
        verify(groupMemberMapper).selectListByGroupIdAndStatusAndRoles(
                10L, CommonStatusEnum.ENABLE.getStatus(), roles);
    }

}
