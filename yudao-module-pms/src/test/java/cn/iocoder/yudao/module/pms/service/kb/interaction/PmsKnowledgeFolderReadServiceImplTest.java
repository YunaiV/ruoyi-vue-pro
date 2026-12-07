package cn.iocoder.yudao.module.pms.service.kb.interaction;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeFolderDO;
import cn.iocoder.yudao.module.pms.dal.mysql.kb.content.PmsKnowledgeFolderMapper;
import cn.iocoder.yudao.module.pms.enums.kb.content.PmsKnowledgeDocumentStatusEnum;
import cn.iocoder.yudao.module.pms.service.kb.content.PmsKnowledgeContentPermissionService;
import cn.iocoder.yudao.module.pms.service.kb.library.PmsKnowledgeLibraryMemberService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_CONTENT_ACCESS_DENIED;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.KNOWLEDGE_FOLDER_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PmsKnowledgeFolderReadServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(PmsKnowledgeFolderReadServiceImpl.class)
public class PmsKnowledgeFolderReadServiceImplTest extends BaseDbUnitTest {

    @Resource
    private PmsKnowledgeFolderReadServiceImpl folderReadService;

    @Resource
    private PmsKnowledgeFolderMapper folderMapper;

    @MockitoBean
    private PmsKnowledgeLibraryMemberService libraryMemberService;
    @MockitoBean
    private PmsKnowledgeContentPermissionService contentPermissionService;

    @Test
    public void testGetReadableFolder_success() {
        // 准备参数
        Long userId = randomLongId();
        // mock 数据
        PmsKnowledgeFolderDO folder = randomFolderDO(PmsKnowledgeDocumentStatusEnum.NORMAL.getStatus());
        folderMapper.insert(folder);

        // 调用
        PmsKnowledgeFolderDO result = folderReadService.getReadableFolder(folder.getId(), userId);
        // 断言：返回文件夹，并且校验了知识库可读和内容可读
        assertEquals(folder.getId(), result.getId());
        verify(libraryMemberService).validateLibraryReadable(folder.getLibraryId(), userId);
        verify(contentPermissionService).validateContentPermissionReadable(
                folder.getPermissionId(), folder.getLibraryId(), userId);
    }

    @Test
    public void testGetReadableFolder_recycled() {
        // 准备参数
        Long userId = randomLongId();
        // mock 数据（文件夹已移入回收站）
        PmsKnowledgeFolderDO folder = randomFolderDO(PmsKnowledgeDocumentStatusEnum.RECYCLED.getStatus());
        folderMapper.insert(folder);

        // 调用，并断言异常
        assertServiceException(() -> folderReadService.getReadableFolder(folder.getId(), userId),
                KNOWLEDGE_FOLDER_NOT_EXISTS);
        // 断言：回收站里的文件夹按不存在处理，不再继续做权限校验
        verify(libraryMemberService, never()).validateLibraryReadable(anyLong(), anyLong());
    }

    @Test
    public void testGetReadableFolder_contentAccessDenied() {
        // 准备参数
        Long userId = randomLongId();
        // mock 数据
        PmsKnowledgeFolderDO folder = randomFolderDO(PmsKnowledgeDocumentStatusEnum.NORMAL.getStatus());
        folderMapper.insert(folder);
        // mock 方法（知识库可读，但没有这个文件夹的内容读取权限）
        when(contentPermissionService.validateContentPermissionReadable(
                folder.getPermissionId(), folder.getLibraryId(), userId))
                .thenThrow(exception(KNOWLEDGE_CONTENT_ACCESS_DENIED));

        // 调用，并断言异常
        assertServiceException(() -> folderReadService.getReadableFolder(folder.getId(), userId),
                KNOWLEDGE_CONTENT_ACCESS_DENIED);
    }

    // ========== 随机对象 ==========

    private PmsKnowledgeFolderDO randomFolderDO(Integer status) {
        return randomPojo(PmsKnowledgeFolderDO.class, folder -> folder.setId(null).setLibraryId(randomLongId())
                .setPermissionId(randomLongId()).setParentId(PmsKnowledgeFolderDO.PARENT_ID_ROOT)
                .setTitle("测试目录").setStatus(status));
    }

}
