package cn.iocoder.yudao.module.pms.service.kb.content;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.pms.controller.admin.kb.content.vo.permission.PmsKnowledgeContentPermissionUpdateReqVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeContentPermissionDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeContentPermissionMemberDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeFolderDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.library.PmsKnowledgeLibraryDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.library.PmsKnowledgeLibraryMemberDO;
import cn.iocoder.yudao.module.pms.dal.mysql.kb.content.PmsKnowledgeContentPermissionMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.kb.content.PmsKnowledgeContentPermissionMemberMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.kb.content.PmsKnowledgeFolderMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.kb.library.PmsKnowledgeLibraryMemberMapper;
import cn.iocoder.yudao.module.pms.enums.kb.content.PmsKnowledgeContentLevelEnum;
import cn.iocoder.yudao.module.pms.enums.kb.library.PmsKnowledgeLibraryMemberLevelEnum;
import cn.iocoder.yudao.module.pms.service.kb.library.PmsKnowledgeLibraryMemberService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_CONTENT_ACCESS_DENIED;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_CONTENT_DELETE_ACCESS_DENIED;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_CONTENT_PERMISSION_MEMBERS_INVALID;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_CONTENT_WRITE_ACCESS_DENIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PmsKnowledgeContentPermissionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(PmsKnowledgeContentPermissionServiceImpl.class)
public class PmsKnowledgeContentPermissionServiceImplTest extends BaseDbUnitTest {

    @Resource
    private PmsKnowledgeContentPermissionServiceImpl permissionService;

    @Resource
    private PmsKnowledgeContentPermissionMapper permissionMapper;
    @Resource
    private PmsKnowledgeContentPermissionMemberMapper permissionMemberMapper;
    @Resource
    private PmsKnowledgeFolderMapper folderMapper;
    @Resource
    private PmsKnowledgeLibraryMemberMapper libraryMemberMapper;

    @MockitoBean
    private PmsKnowledgeLibraryMemberService libraryMemberService;
    @MockitoBean
    private PmsKnowledgeFolderService folderService;
    @MockitoBean
    private PmsKnowledgeDocumentService documentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PermissionApi permissionApi;

    @Test
    public void testCreateDefaultPermission() {
        // 准备参数
        Long libraryId = randomLongId();
        Long userId = randomLongId();

        // 调用
        Long permissionId = permissionService.createDefaultContentPermission(libraryId, userId);

        // 断言
        PmsKnowledgeContentPermissionDO permission = permissionMapper.selectById(permissionId);
        assertNotNull(permission);
        assertEquals(libraryId, permission.getLibraryId());
        assertTrue(permission.getOpenStatus());
        assertEquals(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel(), permission.getOpenLevel());
        PmsKnowledgeContentPermissionMemberDO owner = permissionMemberMapper.selectByPermissionIdAndUserId(permissionId, userId);
        assertNotNull(owner);
        assertEquals(PmsKnowledgeContentLevelEnum.MANAGE.getLevel(), owner.getLevel());
    }

    @Test
    public void testGetCurrentUserLevel_openBeforeUserAndDept() {
        // mock 数据
        Long libraryId = randomLongId();
        Long userId = randomLongId();
        Long deptId = randomLongId();
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, true,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId()).setDeptId(deptId)
                .setLevel(PmsKnowledgeContentLevelEnum.DOWNLOAD.getLevel()));
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId()).setUserId(userId)
                .setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()));

        // mock 方法
        when(libraryMemberService.isLibraryAdmin(libraryId, userId)).thenReturn(false);
        when(adminUserApi.getUser(userId)).thenReturn(new AdminUserRespDTO().setId(userId).setDeptId(deptId));

        // 调用
        Integer level = permissionService.getCurrentUserContentPermissionLevel(permission.getId(), libraryId, userId);

        // 断言
        assertEquals(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel(), level);
    }

    @Test
    public void testGetContentPermissionMemberList_readableUser() {
        // mock 数据
        Long libraryId = randomLongId();
        Long userId = randomLongId();
        Long collaboratorUserId = randomLongId();
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, true,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO()
                .setPermissionId(permission.getId()).setUserId(collaboratorUserId)
                .setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()));

        // mock 方法
        when(libraryMemberService.isLibraryAdmin(libraryId, userId)).thenReturn(false);
        when(adminUserApi.getUser(userId)).thenReturn(new AdminUserRespDTO().setId(userId));

        // 调用
        Set<Long> memberUserIds = new LinkedHashSet<>();
        permissionService.getContentPermissionMemberList(permission.getId(), userId)
                .forEach(member -> memberUserIds.add(member.getUserId()));

        // 断言
        assertEquals(Collections.singleton(collaboratorUserId), memberUserIds);
        verify(libraryMemberService).validateLibraryReadable(libraryId, userId);
    }

    @Test
    public void testGetCurrentUserLevel_privateDenied() {
        // mock 数据
        Long libraryId = randomLongId();
        Long userId = randomLongId();
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(permission);

        // mock 方法
        when(libraryMemberService.isLibraryAdmin(libraryId, userId)).thenReturn(false);
        when(adminUserApi.getUser(userId)).thenReturn(new AdminUserRespDTO().setId(userId));

        // 调用
        Integer level = permissionService.getCurrentUserContentPermissionLevel(permission.getId(), libraryId, userId);

        // 断言
        assertNull(level);
    }

    @Test
    public void testCloneContentPermissionList_copiesMembersAndChangesLibrary() {
        // 准备参数
        Long sourceLibraryId = randomLongId();
        Long targetLibraryId = randomLongId();
        Long userId = randomLongId();
        // mock 数据
        PmsKnowledgeContentPermissionDO source = randomPermissionDO(sourceLibraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(source);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(source.getId()).setUserId(userId)
                .setLevel(PmsKnowledgeContentLevelEnum.MANAGE.getLevel()));

        // 调用
        Map<Long, Long> clonedPermissionIdMap = permissionService.cloneContentPermissionList(
                Collections.singleton(source.getId()), targetLibraryId);
        // 断言
        Long targetPermissionId = clonedPermissionIdMap.get(source.getId());
        assertNotNull(targetPermissionId);
        assertNotEquals(source.getId(), targetPermissionId);
        PmsKnowledgeContentPermissionDO target = permissionMapper.selectById(targetPermissionId);
        assertEquals(targetLibraryId, target.getLibraryId());
        assertFalse(target.getOpenStatus());
        assertNotNull(permissionMemberMapper.selectByPermissionIdAndUserId(targetPermissionId, userId));
    }

    @Test
    public void testGetReadablePermissionIds_batchAcrossLibraries() {
        // mock 数据
        Long userId = randomLongId();
        Long deptId = randomLongId();
        Long adminLibraryId = randomLongId();
        Long collaboratorLibraryId = randomLongId();
        Long deniedLibraryId = randomLongId();
        PmsKnowledgeContentPermissionDO adminPermission = randomPermissionDO(adminLibraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(adminPermission);
        PmsKnowledgeContentPermissionDO collaboratorPermission = randomPermissionDO(collaboratorLibraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(collaboratorPermission);
        PmsKnowledgeContentPermissionDO deniedPermission = randomPermissionDO(deniedLibraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(deniedPermission);
        libraryMemberMapper.insert(new PmsKnowledgeLibraryMemberDO().setLibraryId(adminLibraryId).setUserId(userId)
                .setLevel(PmsKnowledgeLibraryMemberLevelEnum.ADMIN.getLevel()));
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO()
                .setPermissionId(collaboratorPermission.getId()).setDeptId(deptId)
                .setLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel()));

        // mock 方法
        when(adminUserApi.getUser(userId)).thenReturn(new AdminUserRespDTO().setId(userId).setDeptId(deptId));

        // 调用
        Set<Long> permissionIds = permissionService.getReadableContentPermissionIdSet(
                Arrays.asList(adminLibraryId, collaboratorLibraryId, deniedLibraryId), userId);

        // 断言
        assertEquals(new LinkedHashSet<>(Arrays.asList(adminPermission.getId(), collaboratorPermission.getId())),
                permissionIds);
        verify(libraryMemberService, never()).isLibraryAdmin(anyLong(), anyLong());
    }

    @Test
    public void testDeleteUnusedContentPermissionList_preservesReferencedPermission() {
        // mock 数据
        Long libraryId = randomLongId();
        PmsKnowledgeContentPermissionDO referenced = randomPermissionDO(libraryId, true,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(referenced);
        PmsKnowledgeContentPermissionDO unused = randomPermissionDO(libraryId, true,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(unused);
        folderMapper.insert(new PmsKnowledgeFolderDO().setLibraryId(libraryId).setPermissionId(referenced.getId())
                .setParentId(0L).setTitle("测试目录").setStatus(1));
        // mock 方法
        when(folderService.getExistingContentPermissionIdSet(anyCollection()))
                .thenReturn(Collections.singleton(referenced.getId()));
        when(documentService.getExistingContentPermissionIdSet(anyCollection()))
                .thenReturn(Collections.emptySet());

        // 调用
        permissionService.deleteUnusedContentPermissionList(new LinkedHashSet<>(
                Arrays.asList(referenced.getId(), unused.getId())));
        // 断言
        assertNotNull(permissionMapper.selectById(referenced.getId()));
        assertNull(permissionMapper.selectById(unused.getId()));
    }

    @Test
    public void testValidateContentPermission_privateMemberLevel() {
        // 准备参数
        Long libraryId = randomLongId();
        Long previewUserId = randomLongId();
        Long otherUserId = randomLongId();
        // mock 数据（私有内容：一名只有预览级别的协作者；libraryMemberService 没有打桩，用户都不是库管理员）
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.EDIT.getLevel());
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(previewUserId).setLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel()));
        // 准备参数
        Long permissionId = permission.getId();

        // 调用：预览级别的协作者可以读取
        Integer level = permissionService.validateContentPermissionReadable(permissionId, libraryId, previewUserId);
        // 断言
        assertEquals(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel(), level);

        // 调用，并断言异常：预览级别不能编辑、不能删除
        assertServiceException(() -> permissionService.validateContentPermissionWritable(
                permissionId, libraryId, previewUserId), KNOWLEDGE_CONTENT_WRITE_ACCESS_DENIED);
        assertServiceException(() -> permissionService.validateContentPermissionDeletable(
                permissionId, libraryId, previewUserId), KNOWLEDGE_CONTENT_DELETE_ACCESS_DENIED);
        // 调用，并断言异常：私有内容的公开级别不生效，不是协作者的用户不能读取
        assertServiceException(() -> permissionService.validateContentPermissionReadable(
                permissionId, libraryId, otherUserId), KNOWLEDGE_CONTENT_ACCESS_DENIED);
    }

    @Test
    public void testUpdateContentPermission_success() {
        // 准备参数
        Long libraryId = randomLongId();
        Long creatorId = randomLongId();
        Long oldUserId = randomLongId();
        Long newUserId = randomLongId();
        Long newDeptId = randomLongId();
        // mock 数据（私有内容：创建人是管理级别的协作者，另有一名旧协作者）
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permission.setCreator(String.valueOf(creatorId));
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(creatorId).setLevel(PmsKnowledgeContentLevelEnum.MANAGE.getLevel()));
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(oldUserId).setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()));
        // mock 数据（另一条内容权限的协作者，不应被波及）
        PmsKnowledgeContentPermissionDO otherPermission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(otherPermission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(otherPermission.getId())
                .setUserId(oldUserId).setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()));
        // mock 数据（新协作者和新部门都是知识库成员）
        libraryMemberMapper.insert(new PmsKnowledgeLibraryMemberDO().setLibraryId(libraryId).setUserId(newUserId)
                .setLevel(PmsKnowledgeLibraryMemberLevelEnum.MEMBER.getLevel()));
        libraryMemberMapper.insert(new PmsKnowledgeLibraryMemberDO().setLibraryId(libraryId).setDeptId(newDeptId)
                .setLevel(PmsKnowledgeLibraryMemberLevelEnum.MEMBER.getLevel()));
        // mock 方法（私有知识库）
        when(libraryMemberService.validateLibraryReadable(libraryId, creatorId))
                .thenReturn(new PmsKnowledgeLibraryDO().setId(libraryId).setOpenStatus(false));
        // 准备参数
        PmsKnowledgeContentPermissionUpdateReqVO reqVO = new PmsKnowledgeContentPermissionUpdateReqVO()
                .setId(permission.getId()).setOpenStatus(true)
                .setOpenLevel(PmsKnowledgeContentLevelEnum.DOWNLOAD.getLevel())
                .setMembers(Arrays.asList(
                        new PmsKnowledgeContentPermissionUpdateReqVO.Member().setUserId(newUserId)
                                .setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()),
                        new PmsKnowledgeContentPermissionUpdateReqVO.Member().setDeptId(newDeptId)
                                .setLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel())));

        // 调用
        permissionService.updateContentPermission(reqVO, creatorId);
        // 断言：公开设置已更新，所属知识库不变
        PmsKnowledgeContentPermissionDO dbPermission = permissionMapper.selectById(permission.getId());
        assertTrue(dbPermission.getOpenStatus());
        assertEquals(PmsKnowledgeContentLevelEnum.DOWNLOAD.getLevel(), dbPermission.getOpenLevel());
        assertEquals(libraryId, dbPermission.getLibraryId());
        // 断言：协作者整组替换，创建人固定保留管理级别
        List<PmsKnowledgeContentPermissionMemberDO> members = permissionMemberMapper
                .selectListByPermissionId(permission.getId());
        assertEquals(3, members.size());
        assertEquals(PmsKnowledgeContentLevelEnum.MANAGE.getLevel(),
                permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), creatorId).getLevel());
        assertEquals(PmsKnowledgeContentLevelEnum.EDIT.getLevel(),
                permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), newUserId).getLevel());
        assertNull(permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), oldUserId));
        assertTrue(members.stream().anyMatch(member -> newDeptId.equals(member.getDeptId())
                && PmsKnowledgeContentLevelEnum.PREVIEW.getLevel().equals(member.getLevel())));
        // 断言：另一条内容权限的协作者没有被波及
        assertNotNull(permissionMemberMapper.selectByPermissionIdAndUserId(otherPermission.getId(), oldUserId));
    }

    @Test
    public void testUpdateContentPermission_notManager() {
        // 准备参数
        Long libraryId = randomLongId();
        Long editorId = randomLongId();
        // mock 数据（私有内容：操作人只有编辑级别）
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(editorId).setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel()));
        // mock 方法
        when(libraryMemberService.validateLibraryReadable(libraryId, editorId))
                .thenReturn(new PmsKnowledgeLibraryDO().setId(libraryId).setOpenStatus(false));
        // 准备参数
        PmsKnowledgeContentPermissionUpdateReqVO reqVO = new PmsKnowledgeContentPermissionUpdateReqVO()
                .setId(permission.getId()).setOpenStatus(true)
                .setOpenLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel())
                .setMembers(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> permissionService.updateContentPermission(reqVO, editorId),
                KNOWLEDGE_CONTENT_WRITE_ACCESS_DENIED);
        // 断言：公开设置和协作者都没有变化
        assertFalse(permissionMapper.selectById(permission.getId()).getOpenStatus());
        assertNotNull(permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), editorId));
    }

    @Test
    public void testUpdateContentPermission_memberNotInPrivateLibrary() {
        // 准备参数
        Long libraryId = randomLongId();
        Long creatorId = randomLongId();
        Long outsiderId = randomLongId();
        // mock 数据（私有内容：创建人是管理级别的协作者）
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permission.setCreator(String.valueOf(creatorId));
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(creatorId).setLevel(PmsKnowledgeContentLevelEnum.MANAGE.getLevel()));
        // mock 数据（另一个知识库的成员，不算当前知识库的成员）
        libraryMemberMapper.insert(new PmsKnowledgeLibraryMemberDO().setLibraryId(randomLongId()).setUserId(outsiderId)
                .setLevel(PmsKnowledgeLibraryMemberLevelEnum.MEMBER.getLevel()));
        // mock 方法（私有知识库）
        when(libraryMemberService.validateLibraryReadable(libraryId, creatorId))
                .thenReturn(new PmsKnowledgeLibraryDO().setId(libraryId).setOpenStatus(false));
        // 准备参数
        PmsKnowledgeContentPermissionUpdateReqVO reqVO = new PmsKnowledgeContentPermissionUpdateReqVO()
                .setId(permission.getId()).setOpenStatus(false)
                .setOpenLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel())
                .setMembers(Collections.singletonList(new PmsKnowledgeContentPermissionUpdateReqVO.Member()
                        .setUserId(outsiderId).setLevel(PmsKnowledgeContentLevelEnum.EDIT.getLevel())));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.updateContentPermission(reqVO, creatorId),
                KNOWLEDGE_CONTENT_PERMISSION_MEMBERS_INVALID);
        // 断言：没有写入新的协作者
        assertNull(permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), outsiderId));
    }

    @Test
    public void testUpdateContentPermission_creatorInMembers() {
        // 准备参数
        Long libraryId = randomLongId();
        Long creatorId = randomLongId();
        // mock 数据（私有内容：创建人是管理级别的协作者）
        PmsKnowledgeContentPermissionDO permission = randomPermissionDO(libraryId, false,
                PmsKnowledgeContentLevelEnum.PREVIEW.getLevel());
        permission.setCreator(String.valueOf(creatorId));
        permissionMapper.insert(permission);
        permissionMemberMapper.insert(new PmsKnowledgeContentPermissionMemberDO().setPermissionId(permission.getId())
                .setUserId(creatorId).setLevel(PmsKnowledgeContentLevelEnum.MANAGE.getLevel()));
        // mock 方法
        when(libraryMemberService.validateLibraryReadable(libraryId, creatorId))
                .thenReturn(new PmsKnowledgeLibraryDO().setId(libraryId).setOpenStatus(true));
        // 准备参数（把创建人降成预览级别）
        PmsKnowledgeContentPermissionUpdateReqVO reqVO = new PmsKnowledgeContentPermissionUpdateReqVO()
                .setId(permission.getId()).setOpenStatus(false)
                .setOpenLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel())
                .setMembers(Collections.singletonList(new PmsKnowledgeContentPermissionUpdateReqVO.Member()
                        .setUserId(creatorId).setLevel(PmsKnowledgeContentLevelEnum.PREVIEW.getLevel())));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.updateContentPermission(reqVO, creatorId),
                KNOWLEDGE_CONTENT_PERMISSION_MEMBERS_INVALID);
        // 断言：创建人仍是管理级别
        assertEquals(PmsKnowledgeContentLevelEnum.MANAGE.getLevel(),
                permissionMemberMapper.selectByPermissionIdAndUserId(permission.getId(), creatorId).getLevel());
    }

    // ========== 随机对象 ==========

    private PmsKnowledgeContentPermissionDO randomPermissionDO(Long libraryId, boolean openStatus,
                                                               Integer openLevel) {
        return randomPojo(PmsKnowledgeContentPermissionDO.class, permission -> permission.setId(null)
                .setLibraryId(libraryId).setOpenStatus(openStatus).setOpenLevel(openLevel)
                .setCreator(String.valueOf(randomLongId())));
    }

}
