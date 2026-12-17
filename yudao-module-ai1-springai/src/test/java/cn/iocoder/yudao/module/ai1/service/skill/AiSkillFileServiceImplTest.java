package cn.iocoder.yudao.module.ai1.service.skill;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileContentReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileCreateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileMoveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileRenameReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.skill.AiSkillFileMapper;
import cn.iocoder.yudao.module.ai1.enums.skill.AiSkillFileTypeEnum;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSkillFileServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiSkillFileServiceImpl.class)
public class AiSkillFileServiceImplTest extends BaseDbUnitTest {

    private static final Long SKILL_ID = 1L;
    private static final String SKILL_NAME = "order-analysis";

    @Resource
    private AiSkillFileServiceImpl skillFileService;

    @Resource
    private AiSkillFileMapper skillFileMapper;

    @MockitoBean
    private AiSkillService skillService;

    @BeforeEach
    public void setUp() {
        // mock 技能
        when(skillService.validateSkillExists(eq(SKILL_ID)))
                .thenReturn(new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME));
    }

    // ========== 固定文件 ==========

    @Test
    public void testCreateDefaultSkillFileList() {
        // 准备参数
        AiSkillDO skill = new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME).setDescription("订单统计\r\n口径");

        // 调用
        skillFileService.createDefaultSkillFileList(skill);
        // 断言：固定节点 SKILL.md、scripts/、reference/
        List<AiSkillFileDO> files = skillFileMapper.selectListBySkillId(SKILL_ID);
        assertEquals(3, files.size());
        assertTrue(files.stream().allMatch(file -> Boolean.TRUE.equals(file.getLocked())
                && AiSkillFileDO.PARENT_ID_ROOT.equals(file.getParentId())));
        // 断言：SKILL.md 头信息，描述保持单行
        AiSkillFileDO skillFile = skillFileMapper.selectBySkillIdAndParentIdAndName(
                SKILL_ID, AiSkillFileDO.PARENT_ID_ROOT, AiSkillFileDO.NAME_SKILL);
        assertTrue(skillFile.getContent().startsWith("---\nname: order-analysis\ndescription: 订单统计  口径\n---"));
        assertEquals(StrUtil.utf8Bytes(skillFile.getContent()).length, skillFile.getFileSize());
        assertEquals("订单统计  口径", AiSkillFileServiceImpl.validateSkillFrontmatter(
                new AiSkillDO().setName(SKILL_NAME), skillFile.getContent()));
    }

    @Test
    public void testCreateDefaultSkillFileList_descriptionInvalid() {
        // 调用，并断言异常：生成的 SKILL.md 必须能原样保存
        assertServiceException(() -> skillFileService.createDefaultSkillFileList(
                new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME).setDescription(" \n ")),
                SKILL_FILE_SKILL_MD_INVALID, "缺少 description");
        assertServiceException(() -> skillFileService.createDefaultSkillFileList(
                new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME).setDescription("> 多行")),
                SKILL_FILE_SKILL_MD_INVALID, "description 需要写在一行");
        // 断言
        assertTrue(skillFileMapper.selectListBySkillId(SKILL_ID).isEmpty());
    }

    // ========== 新建 / 重命名 / 移动 / 删除 ==========

    @Test
    public void testCreateSkillFile_success() {
        // 准备参数
        AiSkillFileCreateReqVO reqVO = buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT, " guide.MD ",
                AiSkillFileTypeEnum.FILE.getType());

        // 调用
        Long id = skillFileService.createSkillFile(reqVO);
        // 断言
        AiSkillFileDO file = skillFileMapper.selectById(id);
        assertEquals("guide.MD", file.getName());
        assertEquals("md", file.getFileType());
        assertTrue(file.getContent().startsWith("# 新文档"));
        assertEquals(StrUtil.utf8Bytes(file.getContent()).length, file.getFileSize());
        assertFalse(file.getLocked());
    }

    @Test
    public void testCreateSkillFile_typeNotSupported() {
        // 调用，并断言异常：只允许文本文件
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "stats.py", AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_TYPE_NOT_SUPPORTED,
                "stats.py", "md、txt、json、yaml、yml、csv");
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "README", AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_TYPE_NOT_SUPPORTED,
                "README", "md、txt、json、yaml、yml、csv");
    }

    @Test
    public void testCreateSkillFile_nameInvalid() {
        // 调用，并断言异常
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "..", AiSkillFileTypeEnum.DIRECTORY.getType())), SKILL_FILE_NAME_INVALID, 200);
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "a/b.md", AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_NAME_INVALID, 200);
    }

    @Test
    public void testCreateSkillFile_duplicate() {
        // mock 数据
        insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用，并断言异常
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "a.md", AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_NAME_DUPLICATE, "a.md");
    }

    @Test
    public void testCreateSkillFile_duplicateIgnoreCase() {
        // mock 数据
        insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "Guide", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用，并断言异常：仅大小写不同视为重名
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "guide", AiSkillFileTypeEnum.DIRECTORY.getType())), SKILL_FILE_NAME_DUPLICATE, "guide");
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "A.md", AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_NAME_DUPLICATE, "A.md");
        // 文件与目录同名
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "a.md", AiSkillFileTypeEnum.DIRECTORY.getType())), SKILL_FILE_NAME_DUPLICATE, "a.md");
    }

    @Test
    public void testRenameAndMoveSkillFile_conflict() {
        // mock 数据
        AiSkillFileDO dir = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "docs", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        insertSkillFile(dir.getId(), "B.md", AiSkillFileTypeEnum.FILE.getType(), false);
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false);
        AiSkillFileDO other = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "b.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 重命名为仅大小写不同的已有名称
        AiSkillFileRenameReqVO renameReqVO = new AiSkillFileRenameReqVO();
        renameReqVO.setId(file.getId());
        renameReqVO.setName("Docs.md");
        skillFileService.renameSkillFile(renameReqVO); // 与目录 docs 名称不同，允许
        // 目录重命名为与文件仅大小写不同
        renameReqVO.setId(dir.getId());
        renameReqVO.setName("DOCS.MD");
        assertServiceException(() -> skillFileService.renameSkillFile(renameReqVO), SKILL_FILE_NAME_DUPLICATE, "DOCS.MD");
        // 移动到目标目录，与其中已有文件仅大小写不同
        AiSkillFileMoveReqVO moveReqVO = new AiSkillFileMoveReqVO();
        moveReqVO.setId(other.getId());
        moveReqVO.setParentId(dir.getId());
        assertServiceException(() -> skillFileService.moveSkillFile(moveReqVO), SKILL_FILE_NAME_DUPLICATE, "b.md");
    }

    @Test
    public void testRenameSkillFile_locked() {
        // mock 数据
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, AiSkillFileDO.NAME_SKILL,
                AiSkillFileTypeEnum.FILE.getType(), true);
        // 准备参数
        AiSkillFileRenameReqVO reqVO = new AiSkillFileRenameReqVO();
        reqVO.setId(file.getId());
        reqVO.setName("README.md");

        // 调用，并断言异常
        assertServiceException(() -> skillFileService.renameSkillFile(reqVO), SKILL_FILE_LOCKED, "重命名");
    }

    @Test
    public void testRenameSkillFile_success() {
        // mock 数据
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false);
        // 准备参数
        AiSkillFileRenameReqVO reqVO = new AiSkillFileRenameReqVO();
        reqVO.setId(file.getId());
        reqVO.setName("a.json");

        // 调用
        skillFileService.renameSkillFile(reqVO);
        // 断言
        AiSkillFileDO dbFile = skillFileMapper.selectById(file.getId());
        assertEquals("a.json", dbFile.getName());
        assertEquals("json", dbFile.getFileType());
    }

    @Test
    public void testMoveSkillFile_toDescendant() {
        // mock 数据：a/ → a/b/
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileDO b = insertSkillFile(a.getId(), "b", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        // 准备参数
        AiSkillFileMoveReqVO reqVO = new AiSkillFileMoveReqVO();
        reqVO.setId(a.getId());
        reqVO.setParentId(b.getId());

        // 调用，并断言异常
        assertServiceException(() -> skillFileService.moveSkillFile(reqVO), SKILL_FILE_MOVE_TO_DESCENDANT);
    }

    @Test
    public void testDeleteSkillFile_directory() {
        // mock 数据：a/ → a/b.md
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileDO b = insertSkillFile(a.getId(), "b.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用
        skillFileService.deleteSkillFile(a.getId());
        // 断言：递归删除后代
        assertNull(skillFileMapper.selectById(a.getId()));
        assertNull(skillFileMapper.selectById(b.getId()));
    }

    @Test
    public void testCreateSkillFile_parentInvalid() {
        // mock 数据：父节点是文件
        AiSkillFileDO parent = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.txt", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用，并断言异常：父节点是文件、父节点不存在
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(parent.getId(), "b.txt",
                AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_PARENT_INVALID);
        assertServiceException(() -> skillFileService.createSkillFile(buildCreateReqVO(99999L, "b.txt",
                AiSkillFileTypeEnum.FILE.getType())), SKILL_FILE_PARENT_NOT_EXISTS);
    }

    @Test
    public void testMoveSkillFile_success() {
        // mock 数据
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileDO c = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "c.txt", AiSkillFileTypeEnum.FILE.getType(), false);
        // 准备参数
        AiSkillFileMoveReqVO reqVO = new AiSkillFileMoveReqVO();
        reqVO.setId(c.getId());
        reqVO.setParentId(a.getId());

        // 调用
        skillFileService.moveSkillFile(reqVO);
        // 断言
        assertEquals(a.getId(), skillFileMapper.selectById(c.getId()).getParentId());
    }

    @Test
    public void testMoveSkillFile_toSelf() {
        // mock 数据
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileMoveReqVO reqVO = new AiSkillFileMoveReqVO();
        reqVO.setId(a.getId());
        reqVO.setParentId(a.getId());

        // 调用，并断言异常
        assertServiceException(() -> skillFileService.moveSkillFile(reqVO), SKILL_FILE_MOVE_TO_SELF);
    }

    @Test
    public void testUpdateSkillFileContent_directory() {
        // mock 数据
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);

        // 调用，并断言异常
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(a.getId(), "x")),
                SKILL_FILE_NOT_FILE);
    }

    @Test
    public void testDeleteSkillFile_cascadeAndRecreate() {
        // mock 数据：a/ → a/b/ → a/b/c.txt，以及同级 d.txt
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileDO b = insertSkillFile(a.getId(), "b", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        insertSkillFile(b.getId(), "c.txt", AiSkillFileTypeEnum.FILE.getType(), false);
        AiSkillFileDO d = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "d.txt", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用：递归删除后，同名目录可再次创建
        skillFileService.deleteSkillFile(a.getId());
        Long newId = skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT, "a",
                AiSkillFileTypeEnum.DIRECTORY.getType()));
        // 断言
        List<AiSkillFileDO> files = skillFileMapper.selectListBySkillId(SKILL_ID);
        assertEquals(2, files.size());
        assertTrue(files.stream().map(AiSkillFileDO::getId).collect(Collectors.toList()).containsAll(asList(d.getId(), newId)));
    }

    @Test
    public void testDeleteSkillFile_largeTree() {
        // mock 数据：a/ 下先有 Short.MAX_VALUE 个空目录，最后是 a/sub/c.txt，广度遍历时 sub 排在最后
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        List<AiSkillFileDO> directories = new ArrayList<>();
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            directories.add(AiSkillFileDO.builder().skillId(SKILL_ID).parentId(a.getId()).name("d" + i)
                    .type(AiSkillFileTypeEnum.DIRECTORY.getType()).fileSize(0).locked(false).sort(i).build());
        }
        skillFileMapper.insertBatch(directories);
        AiSkillFileDO sub = AiSkillFileDO.builder().skillId(SKILL_ID).parentId(a.getId()).name("sub")
                .type(AiSkillFileTypeEnum.DIRECTORY.getType()).fileSize(0).locked(false).sort((int) Short.MAX_VALUE).build();
        skillFileMapper.insert(sub);
        AiSkillFileDO c = insertSkillFile(sub.getId(), "c.txt", AiSkillFileTypeEnum.FILE.getType(), false);
        AiSkillFileDO d = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "d.txt", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用
        skillFileService.deleteSkillFile(a.getId());
        // 断言：最深处的后代也被删除，同级节点不受影响
        assertNull(skillFileMapper.selectById(c.getId()));
        assertEquals(ImmutableList.of(d.getId()), skillFileMapper.selectListBySkillId(SKILL_ID).stream()
                .map(AiSkillFileDO::getId).collect(Collectors.toList()));
    }

    @Test
    public void testDeleteSkillFile_cycle() {
        // mock 数据：异常数据中 a、b 互为父节点，以及同级 d.txt
        AiSkillFileDO a = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        AiSkillFileDO b = insertSkillFile(a.getId(), "b", AiSkillFileTypeEnum.DIRECTORY.getType(), false);
        skillFileMapper.updateById(new AiSkillFileDO().setId(a.getId()).setParentId(b.getId()));
        AiSkillFileDO d = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "d.txt", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用
        skillFileService.deleteSkillFile(a.getId());
        // 断言：环上的节点都被删除，且正常结束
        assertNull(skillFileMapper.selectById(a.getId()));
        assertNull(skillFileMapper.selectById(b.getId()));
        assertNotNull(skillFileMapper.selectById(d.getId()));
    }

    @Test
    public void testDeleteSkillFileListBySkillId() {
        // mock 数据：两个技能各有一组固定节点
        Long otherSkillId = SKILL_ID + 1;
        skillFileService.createDefaultSkillFileList(new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME).setDescription("订单统计"));
        skillFileService.createDefaultSkillFileList(new AiSkillDO().setId(otherSkillId).setName("refund-analysis").setDescription("退款统计"));

        // 调用
        skillFileService.deleteSkillFileListBySkillId(SKILL_ID);
        // 断言：该技能下的全部节点被删除，其它技能的节点不受影响
        assertTrue(skillFileMapper.selectListBySkillId(SKILL_ID).isEmpty());
        assertEquals(3, skillFileMapper.selectListBySkillId(otherSkillId).size());
    }

    // ========== 保存内容 ==========

    @Test
    public void testUpdateSkillFileContent_skillFile() {
        // mock 数据
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, AiSkillFileDO.NAME_SKILL,
                AiSkillFileTypeEnum.FILE.getType(), true);
        // 准备参数
        String content = "---\nname: order-analysis\ndescription: \"订单统计口径与报表格式\"\n---\n\n# 订单统计\n";

        // 调用
        skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(), content));
        // 断言：内容、大小
        AiSkillFileDO dbFile = skillFileMapper.selectById(file.getId());
        assertEquals(content, dbFile.getContent());
        assertEquals(StrUtil.utf8Bytes(content).length, dbFile.getFileSize());
        // 断言：头信息的 description 只是模型说明，不回写技能简介
        verify(skillService, never()).validateSkillOwner(any(), any());
    }

    @Test
    public void testUpdateSkillFileContent_skillFileInvalid() {
        // mock 数据
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, AiSkillFileDO.NAME_SKILL,
                AiSkillFileTypeEnum.FILE.getType(), true);

        // 调用，并断言异常：name 与技能名称不一致
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(),
                "---\nname: other\ndescription: 描述\n---\n")), SKILL_FILE_SKILL_MD_INVALID,
                "name(other) 必须与技能名称(order-analysis)一致");
        // 调用，并断言异常：缺少 description
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(),
                "---\nname: order-analysis\n---\n")), SKILL_FILE_SKILL_MD_INVALID, "缺少 description");
        // 调用，并断言异常：没有头信息
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(),
                "# 订单统计\n")), SKILL_FILE_SKILL_MD_INVALID, "必须以 --- 开头");
    }

    @Test
    public void testUpdateSkillFileContent_sizeExceed() {
        // mock 数据
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用，并断言异常：单个文件超过 256 KB
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(),
                StrUtil.repeat('a', 256 * 1024 + 1))), SKILL_FILE_SIZE_EXCEED, 256, 257);
    }

    @Test
    public void testUpdateSkillFileContent_totalSizeExceed() {
        // mock 数据：已有文件合计 1900 KB
        insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "a.md", AiSkillFileTypeEnum.FILE.getType(), false, 1900 * 1024);
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "b.md", AiSkillFileTypeEnum.FILE.getType(), false);

        // 调用，并断言异常：保存 200 KB 后合计超过 2 MB
        assertServiceException(() -> skillFileService.updateSkillFileContent(buildContentReqVO(file.getId(),
                StrUtil.repeat('a', 200 * 1024))), SKILL_FILE_TOTAL_SIZE_EXCEED, 2, 2100);
    }

    // ========== 读取 ==========

    @Test
    public void testReadSkillFile_success() {
        // mock 数据：reference/guide.md
        AiSkillFileDO reference = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, "reference",
                AiSkillFileTypeEnum.DIRECTORY.getType(), true);
        AiSkillFileDO guide = insertSkillFile(reference.getId(), "guide.md", AiSkillFileTypeEnum.FILE.getType(), false);
        skillFileMapper.updateById(new AiSkillFileDO().setId(guide.getId()).setContent("# 报表格式"));
        // 准备参数
        AiSkillDO skill = new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME);

        // 调用：文件
        String result = skillFileService.readSkillFile(skill, "reference/guide.md");
        // 断言
        assertEquals("# 报表格式", result);

        // 调用：目录返回子节点
        String result2 = skillFileService.readSkillFile(skill, "reference");
        // 断言
        assertEquals("路径(reference)是目录，包含：guide.md", result2);

        // 调用：目录列表给出的名称带尾部 /，可原样读取
        String result3 = skillFileService.readSkillFile(skill, "reference/");
        // 断言
        assertEquals("路径(reference/)是目录，包含：guide.md", result3);

        // 调用：不存在
        String result4 = skillFileService.readSkillFile(skill, "reference/none.md");
        // 断言
        assertEquals("技能(order-analysis)中不存在文件(reference/none.md)", result4);

        // 调用：文件路径列表
        List<String> skillFilePathList = skillFileService.getSkillFilePathList(SKILL_ID);
        // 断言
        assertEquals(ImmutableList.of("reference/guide.md"), skillFilePathList);
    }

    @Test
    public void testReadSkillFile_pathInvalid() {
        // 准备参数
        AiSkillDO skill = new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME);

        // 调用：越界、绝对路径、空的路径段（含根路径与重复的尾部 /）
        for (String path : asList("../SKILL.md", "reference/../SKILL.md", "/etc/passwd",
                "reference\\a.md", "./SKILL.md", "reference//a.md", "/", "//", "reference//")) {
            String result = skillFileService.readSkillFile(skill, path);
            // 断言：拒绝
            assertTrue(result.startsWith("路径(" + path + ")不合法"), path);
        }
    }

    @Test
    public void testReadSkillFile_colonName() {
        // mock 数据：名称规则允许冒号，读取规则需要一致
        Long id = skillFileService.createSkillFile(buildCreateReqVO(AiSkillFileDO.PARENT_ID_ROOT,
                "a:guide.md", AiSkillFileTypeEnum.FILE.getType()));
        skillFileMapper.updateById(new AiSkillFileDO().setId(id).setContent("# 冒号"));

        // 调用
        String result = skillFileService.readSkillFile(new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME), "a:guide.md");
        // 断言
        assertEquals("# 冒号", result);
    }

    // ========== 导入、模型说明 ==========

    @Test
    public void testCreateImportedSkillFileList() {
        // 准备参数
        AiSkillDO skill = new AiSkillDO().setId(SKILL_ID).setName(SKILL_NAME);
        String skillMd = "---\nname: order-analysis\ndescription: 订单统计\n---\n# 正文\n";
        AiSkillUtils.ParsedSkill parsed = new AiSkillUtils.ParsedSkill(SKILL_NAME, "订单统计", null,
                asList("reference", "reference/sub", "docs"),
                asList(new AiSkillUtils.ParsedFile("SKILL.md", skillMd),
                        new AiSkillUtils.ParsedFile("reference/sub/a.md", "# a"),
                        new AiSkillUtils.ParsedFile("docs/b.txt", "bb"),
                        new AiSkillUtils.ParsedFile("notes.md", "# notes")));

        // 调用
        skillFileService.createImportedSkillFileList(skill, parsed);
        // 断言：固定节点锁定，导入的其它节点不锁定，路径与大小正确
        List<AiSkillFileDO> files = skillFileMapper.selectListBySkillId(SKILL_ID);
        assertEquals(8, files.size());
        assertTrue(files.stream().filter(f -> asList("SKILL.md", "scripts", "reference").contains(f.getName()))
                .allMatch(AiSkillFileDO::getLocked));
        assertTrue(files.stream().filter(f -> asList("sub", "docs", "a.md", "b.txt", "notes.md").contains(f.getName()))
                .noneMatch(AiSkillFileDO::getLocked));
        // 断言：根级的其它节点接在固定节点之后排序，不与固定节点重号
        Map<String, Integer> rootSorts = files.stream().filter(f -> AiSkillFileDO.PARENT_ID_ROOT.equals(f.getParentId()))
                .collect(Collectors.toMap(AiSkillFileDO::getName, AiSkillFileDO::getSort));
        assertEquals(ImmutableMap.of("SKILL.md", 1, "scripts", 2, "reference", 3, "docs", 4, "notes.md", 5), rootSorts);
        assertEquals(StrUtil.utf8Bytes(skillMd).length, files.stream()
                .filter(f -> "SKILL.md".equals(f.getName())).findFirst().get().getFileSize());
        assertTrue(skillFileService.getSkillFilePathList(SKILL_ID).containsAll(
                asList("SKILL.md", "reference/sub/a.md", "docs/b.txt")));
        assertEquals("# a", skillFileService.readSkillFile(skill, "reference/sub/a.md"));
    }

    @Test
    public void testGetSkillDescriptionMap() {
        // mock 数据：SKILL.md 头信息的 description 是模型说明
        AiSkillFileDO file = insertSkillFile(AiSkillFileDO.PARENT_ID_ROOT, AiSkillFileDO.NAME_SKILL,
                AiSkillFileTypeEnum.FILE.getType(), true);
        skillFileMapper.updateById(new AiSkillFileDO().setId(file.getId())
                .setContent("---\nname: order-analysis\ndescription: 给模型看的说明\n---\n"));

        // 调用
        String result = skillFileService.getSkillDescriptionMap(Collections.singletonList(SKILL_ID)).get(SKILL_ID);
        // 断言
        assertEquals("给模型看的说明", result);
    }

    // ========== 辅助方法 ==========

    private static AiSkillFileCreateReqVO buildCreateReqVO(Long parentId, String name, Integer type) {
        AiSkillFileCreateReqVO reqVO = new AiSkillFileCreateReqVO();
        reqVO.setSkillId(SKILL_ID);
        reqVO.setParentId(parentId);
        reqVO.setName(name);
        reqVO.setType(type);
        return reqVO;
    }

    private static AiSkillFileContentReqVO buildContentReqVO(Long id, String content) {
        AiSkillFileContentReqVO reqVO = new AiSkillFileContentReqVO();
        reqVO.setId(id);
        reqVO.setContent(content);
        return reqVO;
    }

    private AiSkillFileDO insertSkillFile(Long parentId, String name, Integer type, boolean locked) {
        return insertSkillFile(parentId, name, type, locked, 0);
    }

    private AiSkillFileDO insertSkillFile(Long parentId, String name, Integer type, boolean locked, int size) {
        AiSkillFileDO file = AiSkillFileDO.builder().skillId(SKILL_ID).parentId(parentId).name(name).type(type)
                .fileType(AiSkillFileTypeEnum.isFile(type) ? StrUtil.subAfter(name, '.', true) : null)
                .content(AiSkillFileTypeEnum.isFile(type) ? "" : null).fileSize(size).locked(locked).sort(1).build();
        skillFileMapper.insert(file);
        return file;
    }

}
