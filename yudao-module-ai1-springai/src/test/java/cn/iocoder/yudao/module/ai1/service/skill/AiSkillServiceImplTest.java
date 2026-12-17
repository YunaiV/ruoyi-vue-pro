package cn.iocoder.yudao.module.ai1.service.skill;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftOptimizeReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportZipPreviewRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.skill.AiSkillMapper;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.tool.skill.AiSkillToolCallback;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSkillServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiSkillServiceImpl.class)
public class AiSkillServiceImplTest extends BaseDbUnitTest {

    private static final Long AGENT_ID = 10L;
    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long ADMIN_USER_ID = 1L; // admin 账号

    @Resource
    private AiSkillServiceImpl skillService;

    @MockitoSpyBean
    private AiSkillMapper skillMapper;

    @MockitoBean
    private AiSkillFileService skillFileService;
    @MockitoBean
    private AiAgentService agentService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    @SuppressWarnings("unchecked")
    public void setUp() {
        // 事务：单元测试中直接执行
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> ((TransactionCallback<Object>) invocation.getArgument(0)).doInTransaction(null));
    }

    // ========== 我的 ==========

    @Test
    public void testCreateSkillMy_success() {
        // 准备参数
        AiSkillSaveReqVO reqVO = buildSaveReqVO("Order-Analysis", "订单统计\n口径");

        // 调用
        Long id = skillService.createSkillMy(reqVO, USER_ID);
        // 断言：保留大小写，简介保持单行，属于本人且默认私有
        AiSkillDO skill = skillMapper.selectById(id);
        assertEquals("Order-Analysis", skill.getName());
        assertEquals("订单统计 口径", skill.getDescription());
        assertEquals("1.0.0", skill.getVersion());
        assertEquals(USER_ID, skill.getUserId());
        assertFalse(skill.getPublicStatus());
        // 断言：创建固定文件
        verify(skillFileService).createDefaultSkillFileList(argThat(item -> id.equals(item.getId())));
    }

    @Test
    public void testCreateSkillMy_sameNameAllowed() {
        // mock 数据
        AiSkillDO existing = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());

        // 调用：同一所有者、不同所有者都允许重名
        Long id = skillService.createSkillMy(buildSaveReqVO("order-analysis", "描述"), USER_ID);
        Long otherId = skillService.createSkillMy(buildSaveReqVO("order-analysis", "描述"), OTHER_USER_ID);
        // 断言
        assertNotEquals(existing.getId(), id);
        assertEquals("order-analysis", skillMapper.selectById(id).getName());
        assertEquals("order-analysis", skillMapper.selectById(otherId).getName());
    }

    @Test
    public void testDeleteSkillMy_thenRecreateSameName() {
        // mock 数据
        Long id = skillService.createSkillMy(buildSaveReqVO("pdf-reader", "描述"), USER_ID);

        // 调用：删除后同名可再次创建
        skillService.deleteSkillMy(id, USER_ID);
        Long newId = skillService.createSkillMy(buildSaveReqVO("pdf-reader", "描述"), USER_ID);
        // 断言
        assertNull(skillMapper.selectById(id));
        assertNotEquals(id, newId);
        assertEquals("pdf-reader", skillMapper.selectById(newId).getName());
        verify(skillFileService).deleteSkillFileListBySkillId(eq(id));
    }

    @Test
    public void testImportSkillZipMy_success() throws IOException {
        // 准备参数：外层单目录包裹
        byte[] zip = buildZip("pkg/SKILL.md", "---\nname: Order-Analysis\ndescription: 订单统计\n---\n# 正文\n",
                "pkg/reference/guide.md", "# 指南");

        // 调用
        Long id = skillService.importSkillZipMy(zip, USER_ID, false, true);
        // 断言：名称、简介取自头信息，默认私有、启用
        AiSkillDO skill = skillMapper.selectById(id);
        assertEquals("Order-Analysis", skill.getName());
        assertEquals("订单统计", skill.getDescription());
        assertEquals(USER_ID, skill.getUserId());
        assertFalse(skill.getPublicStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), skill.getStatus());
        verify(skillFileService).createImportedSkillFileList(argThat(item -> id.equals(item.getId())),
                argThat(parsed -> parsed.files().size() == 2));
    }

    @Test
    public void testImportSkillZipMy_sameNameAllowed() throws IOException {
        // mock 数据
        AiSkillDO existing = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\n---\n");

        // 调用：同名允许导入
        Long id = skillService.importSkillZipMy(zip, USER_ID, false, true);
        // 断言
        assertNotEquals(existing.getId(), id);
        verify(skillFileService).createImportedSkillFileList(argThat(item -> id.equals(item.getId())), any());
    }

    @Test
    public void testImportSkillZipMy_overwrite() throws IOException {
        // mock 数据：我已有同名技能，已公开、已停用；别人也有一个同名的
        AiSkillDO existing = insertSkill("order-analysis", CommonStatusEnum.DISABLE.getStatus(), USER_ID, true);
        AiSkillDO other = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 新的简介\nversion: 2.1.0\n---\n");

        // 调用
        Long id = skillService.importSkillZipMy(zip, USER_ID, true, true);
        // 断言：保留编号、状态、公开状态，替换简介、版本与文件；别人的不受影响
        assertEquals(existing.getId(), id);
        AiSkillDO skill = skillMapper.selectById(id);
        assertEquals("新的简介", skill.getDescription());
        assertEquals("2.1.0", skill.getVersion());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), skill.getStatus());
        assertTrue(skill.getPublicStatus());
        verify(skillFileService).deleteSkillFileListBySkillId(id);
        verify(skillFileService).createImportedSkillFileList(argThat(item -> id.equals(item.getId())), any());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(other.getId());
        assertEquals(2L, skillMapper.selectCount());
    }

    @Test
    public void testImportSkillZipMy_overwriteKeepsVersionWhenAbsent() throws IOException {
        // mock 数据
        AiSkillDO existing = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 新的简介\n---\n");

        // 调用：头信息里没有 version
        skillService.importSkillZipMy(zip, USER_ID, true, true);
        // 断言：版本保留原来的
        assertEquals(existing.getVersion(), skillMapper.selectById(existing.getId()).getVersion());
    }

    @Test
    public void testImportSkillZipMy_overwriteNotExists() throws IOException {
        // 准备参数：勾选了覆盖，但没有同名技能
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\nversion: 1.2.0\n---\n");

        // 调用
        Long id = skillService.importSkillZipMy(zip, USER_ID, true, true);
        // 断言：新建，版本取自头信息
        assertEquals("1.2.0", skillMapper.selectById(id).getVersion());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(any());
    }

    @Test
    public void testImportSkillZipMy_overwriteNotExistsWithoutUpdatePermission() throws IOException {
        // mock 数据：别人有同名技能，我没有
        AiSkillDO other = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\n---\n");

        // 调用：勾选了覆盖，但没有更新权限
        Long id = skillService.importSkillZipMy(zip, USER_ID, true, false);
        // 断言：同名按用户区分，没有可覆盖的技能时新建，不需要更新权限；别人的不受影响
        assertNotEquals(other.getId(), id);
        assertEquals(USER_ID, skillMapper.selectById(id).getUserId());
        assertEquals("order-analysis 的描述", skillMapper.selectById(other.getId()).getDescription());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(any());
    }

    @Test
    public void testImportSkillZipMy_overwriteWithoutUpdatePermission() throws IOException {
        // mock 数据：我已有同名技能
        AiSkillDO existing = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 新的简介\n---\n");

        // 调用，并断言异常：覆盖已有技能需要更新权限
        assertServiceException(() -> skillService.importSkillZipMy(zip, USER_ID, true, false), FORBIDDEN);
        // 断言：技能与文件都没有变化
        assertEquals("order-analysis 的描述", skillMapper.selectById(existing.getId()).getDescription());
        assertEquals(1L, skillMapper.selectCount());
        verifyNoInteractions(skillFileService);
    }

    @Test
    public void testImportSkillZipMy_overwriteAmbiguous() throws IOException {
        // mock 数据：我有两个同名技能
        insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\n---\n");

        // 调用，并断言异常：无法确定覆盖哪一个
        ServiceException ex = assertThrows(ServiceException.class, () -> skillService.importSkillZipMy(zip, USER_ID, true, true));
        assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("无法确定覆盖哪一个"), ex.getMessage());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(any());
    }

    @Test
    public void testImportSkillZipMy_overwriteExactName() throws IOException {
        // mock 数据：我有 Foo、foo；模拟 MySQL 默认排序规则，按名称查询时忽略大小写
        AiSkillDO upper = insertSkill("Foo", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO lower = insertSkill("foo", CommonStatusEnum.ENABLE.getStatus());
        doReturn(Arrays.asList(upper, lower)).when(skillMapper).selectListByUserIdAndName(eq(USER_ID), eq("foo"));
        byte[] zip = buildZip("SKILL.md", "---\nname: foo\ndescription: 新的简介\n---\n");

        // 调用：只覆盖名称完全相同的 foo，不算多条冲突
        Long id = skillService.importSkillZipMy(zip, USER_ID, true, true);
        // 断言
        assertEquals(lower.getId(), id);
        assertEquals("新的简介", skillMapper.selectById(lower.getId()).getDescription());
        assertEquals("Foo 的描述", skillMapper.selectById(upper.getId()).getDescription());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(upper.getId());
    }

    @Test
    public void testImportSkillZipMy_overwriteCaseMismatch() throws IOException {
        // mock 数据：我只有 Foo；模拟 MySQL 默认排序规则，按名称查询时忽略大小写
        AiSkillDO upper = insertSkill("Foo", CommonStatusEnum.ENABLE.getStatus());
        doReturn(singletonList(upper)).when(skillMapper).selectListByUserIdAndName(eq(USER_ID), eq("foo"));
        byte[] zip = buildZip("SKILL.md", "---\nname: foo\ndescription: 新的简介\n---\n");

        // 调用：预览不算已有同名
        assertFalse(skillService.previewSkillZipImportMy(zip, USER_ID).getExists());
        // 调用：勾选覆盖也新建，不覆盖 Foo
        Long id = skillService.importSkillZipMy(zip, USER_ID, true, true);
        // 断言
        assertNotEquals(upper.getId(), id);
        assertEquals("foo", skillMapper.selectById(id).getName());
        assertEquals("Foo 的描述", skillMapper.selectById(upper.getId()).getDescription());
        verify(skillFileService, never()).deleteSkillFileListBySkillId(any());
    }

    @Test
    public void testPreviewSkillZipImportMy() throws IOException {
        // mock 数据：别人有同名技能，不算
        insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        String skillMd = "---\nname: order-analysis\ndescription: 订单统计\nversion: 1.2.0\n---\n# 正文\n";
        byte[] zip = buildZip("pkg/SKILL.md", skillMd, "pkg/reference/guide.md", "# 指南", "pkg/reference/deep/a.json", "{}");

        // 调用
        AiSkillImportZipPreviewRespVO preview = skillService.previewSkillZipImportMy(zip, USER_ID);
        // 断言：只解析，不落库
        assertEquals("order-analysis", preview.getName());
        assertEquals("订单统计", preview.getDescription());
        assertEquals("1.2.0", preview.getVersion());
        assertEquals(3, preview.getFileCount());
        assertEquals(2, preview.getDirectoryCount());
        assertEquals(skillMd, preview.getContent());
        assertFalse(preview.getExists());
        assertEquals(1L, skillMapper.selectCount());
        verifyNoInteractions(skillFileService);

        // mock 数据：我也有了同名技能
        insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        // 调用，并断言
        assertTrue(skillService.previewSkillZipImportMy(zip, USER_ID).getExists());
    }

    @Test
    public void testImportSkillGitMy() {
        // mock 数据：仓库里读出两个文件，跳过一个脚本
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("SKILL.md", "---\nname: sql-daily-report\ndescription: 生成日报\nversion: 1.2.0\n---\n".getBytes(StandardCharsets.UTF_8));
        files.put("reference/schema.md", "# 表结构".getBytes(StandardCharsets.UTF_8));
        try (MockedStatic<AiSkillUtils> skillUtils = mockFetchGit()) {
            skillUtils.when(() -> AiSkillUtils.fetchGit("https://git.example.com/a/b.git", "main", "skills/sql", "secret-token"))
                    .thenReturn(new AiSkillUtils.GitFetchResult(files, 1, singletonList("scripts/run_sql.py")));
            // 准备参数
            AiSkillImportGitReqVO reqVO = new AiSkillImportGitReqVO().setUrl("https://git.example.com/a/b.git")
                    .setBranch("main").setDirectory("skills/sql").setToken("secret-token");

            // 调用：没有更新权限也可以新建
            AiSkillImportGitRespVO result = skillService.importSkillGitMy(reqVO, USER_ID, false);
            // 断言：技能落库，不保存仓库地址与访问令牌；返回没有导入的文件
            AiSkillDO skill = skillMapper.selectById(result.getId());
            assertEquals("sql-daily-report", skill.getName());
            assertEquals("生成日报", skill.getDescription());
            assertEquals("1.2.0", skill.getVersion());
            assertEquals(USER_ID, skill.getUserId());
            assertFalse(skill.getPublicStatus());
            assertEquals("sql-daily-report", result.getName());
            assertEquals(2, result.getFileCount());
            assertEquals(1, result.getSkippedCount());
            assertEquals(singletonList("scripts/run_sql.py"), result.getSkippedPaths());
            assertFalse(reqVO.toString().contains("secret-token"));
            verify(skillFileService).createImportedSkillFileList(argThat(item -> result.getId().equals(item.getId())),
                    argThat(parsed -> parsed.files().size() == 2));

            // 调用：再次导入并覆盖
            reqVO.setOverwrite(true);
            AiSkillImportGitRespVO again = skillService.importSkillGitMy(reqVO, USER_ID, true);
            // 断言：覆盖同一个技能；两次都按请求参数拉取
            assertEquals(result.getId(), again.getId());
            verify(skillFileService).deleteSkillFileListBySkillId(result.getId());
            assertEquals(1L, skillMapper.selectCount());
            skillUtils.verify(() -> AiSkillUtils.fetchGit("https://git.example.com/a/b.git", "main", "skills/sql", "secret-token"),
                    times(2));
        }
    }

    @Test
    public void testImportSkillGitMy_withoutSkillMd() {
        // mock 数据：目录下没有 SKILL.md
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("README.md", "# 说明".getBytes(StandardCharsets.UTF_8));
        try (MockedStatic<AiSkillUtils> skillUtils = mockFetchGit()) {
            skillUtils.when(() -> AiSkillUtils.fetchGit(any(), any(), any(), any()))
                    .thenReturn(new AiSkillUtils.GitFetchResult(files, 0, Collections.emptyList()));

            // 调用，并断言异常
            ServiceException ex = assertThrows(ServiceException.class, () -> skillService.importSkillGitMy(
                    new AiSkillImportGitReqVO().setUrl("https://git.example.com/a/b.git"), USER_ID, true));
            assertEquals(SKILL_IMPORT_INVALID.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("该目录下必须有 SKILL.md"), ex.getMessage());
            assertEquals(0L, skillMapper.selectCount());
        }
    }

    @Test
    public void testImportSkillZipMy_fileFailureInTransaction() throws IOException {
        // mock 数据：写文件失败
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 订单统计\n---\n");
        doThrow(new IllegalStateException("写文件失败")).when(skillFileService).createImportedSkillFileList(any(), any());

        // 调用，并断言异常：技能与文件在同一事务内写入
        assertThrows(IllegalStateException.class, () -> skillService.importSkillZipMy(zip, USER_ID, false, true));
        // 断言
        verify(transactionTemplate).execute(any());
    }

    @Test
    public void testUpdateSkillMy_success() {
        // mock 数据：已公开的技能，本人仍可编辑
        AiSkillDO dbSkill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), USER_ID, true);
        // 准备参数
        AiSkillSaveReqVO reqVO = buildSaveReqVO("other-name", "其它简介");
        reqVO.setId(dbSkill.getId());
        reqVO.setVersion("1.1.0");
        reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 调用
        skillService.updateSkillMy(reqVO, USER_ID);
        // 断言：名称不可修改，简介、版本、状态更新，公开状态不变
        AiSkillDO skill = skillMapper.selectById(dbSkill.getId());
        assertEquals("order-analysis", skill.getName());
        assertEquals("其它简介", skill.getDescription());
        assertEquals("1.1.0", skill.getVersion());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), skill.getStatus());
        assertTrue(skill.getPublicStatus());
    }

    @Test
    public void testUpdateSkillMy_adminPrivateSkill() {
        // mock 数据：admin 账号的私有技能、他人已公开的技能
        AiSkillDO adminSkill = insertSkill("admin-skill", CommonStatusEnum.ENABLE.getStatus(), ADMIN_USER_ID, false);
        AiSkillDO otherPublic = insertSkill("other-public", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiSkillSaveReqVO reqVO = buildSaveReqVO("admin-skill", "其它简介");
        reqVO.setId(adminSkill.getId());

        // 断言：他人不可修改、不可读取，个人精简列表只含公开技能
        assertServiceException(() -> skillService.updateSkillMy(reqVO, OTHER_USER_ID), SKILL_NOT_OWNER);
        assertServiceException(() -> skillService.validateSkillReadable(adminSkill.getId(), OTHER_USER_ID, false),
                SKILL_NOT_EXISTS);
        assertEquals(singletonList(otherPublic.getId()),
                skillService.getUsableSkillList(OTHER_USER_ID).stream().map(AiSkillDO::getId).collect(Collectors.toList()));
        // 断言：控制台精简列表、控制台 Agent 保存只认公开技能
        assertEquals(singletonList(otherPublic.getId()),
                skillService.getUsableSkillList((Long) null).stream().map(AiSkillDO::getId).collect(Collectors.toList()));
        assertServiceException(() -> skillService.validateSkillListPublic(singletonList(adminSkill.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "admin-skill");
        // 断言：admin 作为所有者，个人精简列表可见，可修改
        assertEquals(Arrays.asList(adminSkill.getId(), otherPublic.getId()),
                skillService.getUsableSkillList(ADMIN_USER_ID).stream().map(AiSkillDO::getId).collect(Collectors.toList()));
        skillService.updateSkillMy(reqVO, ADMIN_USER_ID);
        assertEquals("其它简介", skillMapper.selectById(adminSkill.getId()).getDescription());
    }

    @Test
    public void testDeleteSkillMy_success() {
        // mock 数据
        AiSkillDO dbSkill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());

        // 调用
        skillService.deleteSkillMy(dbSkill.getId(), USER_ID);
        // 断言
        assertNull(skillMapper.selectById(dbSkill.getId()));
        verify(skillFileService).deleteSkillFileListBySkillId(eq(dbSkill.getId()));
    }

    @Test
    public void testDeleteSkillMy_failed() {
        // mock 数据
        AiSkillDO used = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO other = insertSkill("other-skill", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        when(agentService.getAgentCountBySkillIds(eq(Collections.singleton(used.getId())))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> skillService.deleteSkillMy(1000L, USER_ID), SKILL_NOT_EXISTS);
        assertServiceException(() -> skillService.deleteSkillMy(other.getId(), USER_ID), SKILL_NOT_OWNER);
        assertServiceException(() -> skillService.deleteSkillMy(used.getId(), USER_ID), SKILL_USED_BY_AGENT);
        // 断言
        assertNotNull(skillMapper.selectById(used.getId()));
    }

    @Test
    public void testValidateSkillReadable() {
        // mock 数据
        AiSkillDO mine = insertSkill("mine", CommonStatusEnum.ENABLE.getStatus(), USER_ID, false);
        AiSkillDO otherPrivate = insertSkill("other-private", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        AiSkillDO otherPublic = insertSkill("other-public", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiSkillDO otherPublicDisable = insertSkill("other-public-off", CommonStatusEnum.DISABLE.getStatus(), OTHER_USER_ID, true);

        // 调用：本人、公开且启用，通过
        assertNotNull(skillService.validateSkillReadable(mine.getId(), USER_ID, false));
        assertNotNull(skillService.validateSkillReadable(otherPublic.getId(), USER_ID, false));
        // 调用，并断言异常：他人私有、公开但停用，按不存在处理
        assertServiceException(() -> skillService.validateSkillReadable(otherPrivate.getId(), USER_ID, false), SKILL_NOT_EXISTS);
        assertServiceException(() -> skillService.validateSkillReadable(otherPublicDisable.getId(), USER_ID, false), SKILL_NOT_EXISTS);
        // 调用：拥有审核权限的管理员可读全部
        assertNotNull(skillService.validateSkillReadable(otherPrivate.getId(), 99L, true));
    }

    // ========== 公开与下架 ==========

    @Test
    public void testUpdateSkillPublicStatus() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);

        // 调用：公开
        skillService.updateSkillPublicStatus(skill.getId(), true);
        assertTrue(skillMapper.selectById(skill.getId()).getPublicStatus());
        // 调用：下架
        skillService.updateSkillPublicStatus(skill.getId(), false);
        assertFalse(skillMapper.selectById(skill.getId()).getPublicStatus());
    }

    @Test
    public void testUpdateSkillPublicStatus_sameNameAllowed() {
        // mock 数据：市场已有同名技能
        insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), USER_ID, false);

        // 调用：允许重名公开
        skillService.updateSkillPublicStatus(skill.getId(), true);
        assertTrue(skillMapper.selectById(skill.getId()).getPublicStatus());
        // 调用，并断言异常：不存在
        assertServiceException(() -> skillService.updateSkillPublicStatus(9999L, true), SKILL_NOT_EXISTS);
    }

    // ========== Agent 绑定 ==========

    @Test
    public void testValidateSkillListUsable() {
        // mock 数据
        AiSkillDO mine = insertSkill("mine", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO otherPrivate = insertSkill("other-private", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        AiSkillDO disable = insertSkill("disable", CommonStatusEnum.DISABLE.getStatus());

        // 调用：本人的启用技能，通过
        skillService.validateSkillListUsable(singletonList(mine.getId()), USER_ID);
        // 调用，并断言异常：他人私有、停用、不存在
        assertServiceException(() -> skillService.validateSkillListUsable(singletonList(otherPrivate.getId()), USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "other-private");
        assertServiceException(() -> skillService.validateSkillListUsable(singletonList(disable.getId()), USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "disable");
        assertServiceException(() -> skillService.validateSkillListUsable(singletonList(9999L), USER_ID),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 9999L);
        // 调用，并断言异常：空用户不拥有私有技能
        assertServiceException(() -> skillService.validateSkillListUsable(singletonList(mine.getId()), null),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "mine");
    }

    @Test
    public void testValidateSkillListPublic() {
        // mock 数据
        AiSkillDO mine = insertSkill("mine", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO otherPublic = insertSkill("other-public", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiSkillDO publicDisable = insertSkill("public-off", CommonStatusEnum.DISABLE.getStatus(), OTHER_USER_ID, true);

        // 调用：启用且公开，通过
        skillService.validateSkillListPublic(singletonList(otherPublic.getId()));
        // 调用，并断言异常：本人私有、公开但停用、不存在
        assertServiceException(() -> skillService.validateSkillListPublic(singletonList(mine.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "mine");
        assertServiceException(() -> skillService.validateSkillListPublic(singletonList(publicDisable.getId())),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", "public-off");
        assertServiceException(() -> skillService.validateSkillListPublic(singletonList(9999L)),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", 9999L);
        // 本人私有技能仍可被本人的私有 Agent 绑定
        skillService.validateSkillListUsable(singletonList(mine.getId()), USER_ID);
    }

    // ========== 对话 ==========

    @Test
    public void testGetUsableSkillList() {
        // mock 数据：启用的、停用的、他人私有的、他人公开的
        AiSkillDO enable = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO disable = insertSkill("refund-policy", CommonStatusEnum.DISABLE.getStatus());
        AiSkillDO otherPrivate = insertSkill("other-private", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        AiSkillDO otherPublic = insertSkill("other-public", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiAgentDO agent = buildAgent(enable.getId(), disable.getId(), otherPrivate.getId(), otherPublic.getId());

        // 调用：Agent 所有者发起会话
        List<AiSkillDO> skills = skillService.getUsableSkillList(agent, USER_ID);
        // 断言：只包含启用、且公开或本人创建的技能
        assertEquals(Arrays.asList("order-analysis", "other-public"), skills.stream().map(AiSkillDO::getName).collect(Collectors.toList()));
        String prompt = AiSkillToolCallback.buildSkillPrompt(skills, Collections.emptyMap());
        assertTrue(prompt.contains("order-analysis"));
        assertFalse(prompt.contains("refund-policy"));

        // 调用：其它用户使用共享 Agent，看不到所有者的私有技能
        List<AiSkillDO> otherUserSkills = skillService.getUsableSkillList(agent, 3L);
        assertEquals(singletonList("other-public"), otherUserSkills.stream().map(AiSkillDO::getName).collect(Collectors.toList()));
    }

    @Test
    public void testGetUsableSkillList_ambiguousName() {
        // mock 数据：同名歧义（本人与市场的技能重名）的技能一律不可用
        AiSkillDO mine = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO market = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        AiSkillDO normal = insertSkill("refund-policy", CommonStatusEnum.ENABLE.getStatus());

        // 调用
        List<AiSkillDO> skills = skillService.getUsableSkillList(buildAgent(mine.getId(), market.getId(), normal.getId()), USER_ID);
        // 断言
        assertEquals(singletonList("refund-policy"), skills.stream().map(AiSkillDO::getName).collect(Collectors.toList()));
    }

    @Test
    public void testReadSkillFile_skillFile() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        mockAgent(skill.getId());
        when(skillFileService.readSkillFile(argThat(item -> skill.getId().equals(item.getId())), eq("SKILL.md")))
                .thenReturn("# 订单统计");
        when(skillFileService.getSkillFilePathList(eq(skill.getId())))
                .thenReturn(Arrays.asList("SKILL.md", "reference/guide.md"));

        // 调用：名称精确匹配，前后空白忽略
        String result = skillService.readSkillFile(AGENT_ID, USER_ID, " order-analysis ", null);
        // 断言：其它文件列表 + SKILL.md 正文
        assertEquals("技能内的其它文件（需要时传入 path 再次调用 read_skill 读取）：\n- reference/guide.md\n\n---\n# 订单统计", result);
    }

    @Test
    public void testReadSkillFile_truncate() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        mockAgent(skill.getId());
        when(skillFileService.readSkillFile(any(), eq("reference/guide.md"))).thenReturn(StrUtil.repeat('a', 16001));

        // 调用
        String result = skillService.readSkillFile(AGENT_ID, USER_ID, "order-analysis", "reference/guide.md");
        // 断言：超长截断，并明确提示
        assertTrue(result.startsWith(StrUtil.repeat('a', 16000) + "\n\n[内容过长已截断：共 16001 字，本次仅返回前 16000 字]"));
    }

    @Test
    public void testReadSkillFile_refused() {
        // mock 数据
        AiSkillDO enable = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO disable = insertSkill("refund-policy", CommonStatusEnum.DISABLE.getStatus());
        AiSkillDO otherPrivate = insertSkill("other-private", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, false);
        insertSkill("not-bound", CommonStatusEnum.ENABLE.getStatus());
        mockAgent(enable.getId(), disable.getId(), otherPrivate.getId());

        // 调用：停用、他人私有、未绑定、不存在，都拒绝
        String result = skillService.readSkillFile(AGENT_ID, USER_ID, "refund-policy", null);
        String result2 = skillService.readSkillFile(AGENT_ID, USER_ID, "other-private", null);
        String result3 = skillService.readSkillFile(AGENT_ID, USER_ID, "not-bound", null);
        String result4 = skillService.readSkillFile(AGENT_ID, USER_ID, "none", null);
        // 断言
        assertEquals("技能(refund-policy)已停用或不可用", result);
        assertEquals("技能(other-private)已停用或不可用", result2);
        assertEquals("技能(not-bound)已停用或不可用", result3);
        assertEquals("技能(none)已停用或不可用", result4);

        // 调用：Agent 不存在
        String result5 = skillService.readSkillFile(AGENT_ID + 1, USER_ID, "order-analysis", null);
        // 断言
        assertEquals("技能(order-analysis)已停用或不可用", result5);

        // 调用：其它用户使用共享 Agent
        String result6 = skillService.readSkillFile(AGENT_ID, 3L, "order-analysis", null);
        // 断言：读不到所有者的私有技能，也读不到已下架的技能
        assertEquals("技能(order-analysis)已停用或不可用", result6);
        verify(skillFileService, never()).readSkillFile(any(), any());
    }

    @Test
    public void testSkillToolCallback_call() {
        // mock 数据：公开的技能，会话用户为其它用户
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        mockAgent(skill.getId());
        when(skillFileService.readSkillFile(any(), any())).thenReturn("内容");
        AiSkillToolCallback readSkill = new AiSkillToolCallback(AGENT_ID, 3L, null, skillService);

        // 调用：未传 path
        String withoutPath = readSkill.call("{\"name\":\"order-analysis\"}");
        // 断言：读取 SKILL.md
        assertEquals("内容", withoutPath);
        verify(skillFileService).readSkillFile(any(), eq("SKILL.md"));

        // 调用：传入 path
        String withPath = readSkill.call("{\"name\":\"order-analysis\",\"path\":\"reference/guide.md\"}");
        // 断言：读取指定文件
        assertEquals("内容", withPath);
        verify(skillFileService).readSkillFile(any(), eq("reference/guide.md"));

        // mock 数据：下架技能
        skillMapper.updateById(new AiSkillDO().setId(skill.getId()).setPublicStatus(false));

        // 调用
        String offShelf = readSkill.call("{\"name\":\"order-analysis\"}");
        // 断言：每次读取都重新校验，下架后拒绝
        assertEquals("技能(order-analysis)已停用或不可用", offShelf);
        verify(skillFileService, times(2)).readSkillFile(any(), any());
    }

    // ========== AI 生成 ==========

    @Test
    public void testGenerateSkillDraft_generate() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        mockChatModel("```markdown\n---\nname: order-analysis\ndescription: 订单统计\n---\n\n# 订单统计\n```");

        // 调用
        String content = skillService.generateSkillDraft(USER_ID, buildDraftReqVO(skill.getId(), "输出日报"));
        // 断言：去掉外层代码块
        assertEquals("---\nname: order-analysis\ndescription: 订单统计\n---\n\n# 订单统计\n", content);
    }

    @Test
    public void testOptimizeSkillDraft_addsFrontmatter() {
        // mock 数据：模型漏掉头信息时补上
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        mockChatModel("# 优化后的正文");

        // 调用
        String content = skillService.optimizeSkillDraft(USER_ID, buildOptimizeReqVO(skill.getId(), "更简洁", "# 旧正文"));
        // 断言
        assertTrue(content.startsWith("---\nname: order-analysis\ndescription: order-analysis 的描述\n---"));
        assertTrue(content.contains("# 优化后的正文"));
    }

    @Test
    public void testGenerateSkillDraft_generatePrompt() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        when(skillFileService.getSkillFilePathList(eq(skill.getId()))).thenReturn(Arrays.asList("SKILL.md", "reference/guide.md"));
        ChatModel chatModel = mockChatModel("---\nname: order-analysis\ndescription: 订单统计\n---\n\n# 订单统计\n");

        // 调用
        skillService.generateSkillDraft(USER_ID, buildDraftReqVO(skill.getId(), "输出日报"));
        // 断言：系统提示词覆盖启用条件、缺失/冲突输入、可执行步骤、失败交付、只读与不编造等关键约束
        Prompt prompt = capturePrompt(chatModel);
        String system = prompt.getInstructions().get(0).getText();
        assertTrue(system.contains("何时用、何时不用"));
        assertTrue(system.contains("应向用户问什么"));
        assertTrue(system.contains("互相冲突"));
        assertTrue(system.contains("判断每一步已完成的标准"));
        assertTrue(system.contains("未完成的部分和下一步建议"));
        assertTrue(system.contains("只读的文本技能"));
        assertTrue(system.contains("不编造"));
        assertTrue(system.contains("最小完整版本"));
        assertTrue(system.contains("8000"));
        // 断言：用户消息只有任务与技能信息，包含真实的文件路径（不含 SKILL.md），不重复系统规则
        String user = prompt.getInstructions().get(1).getText();
        assertTrue(user.contains("任务：生成新的 SKILL.md"));
        assertTrue(user.contains("技能名称：order-analysis"));
        assertTrue(user.contains("技能内已有文件：reference/guide.md\n"));
        assertTrue(user.contains("需求：\n输出日报"));
        assertFalse(user.contains("当前 SKILL.md"));
        assertFalse(user.contains("只输出"));
    }

    @Test
    public void testOptimizeSkillDraft_prompt() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        ChatModel chatModel = mockChatModel("---\nname: order-analysis\ndescription: 订单统计\n---\n\n# 订单统计\n");

        // 调用
        skillService.optimizeSkillDraft(USER_ID, buildOptimizeReqVO(skill.getId(), "更简洁", "# 旧正文\n参见 reference/guide.md"));
        // 断言：系统提示词要求遵守优化方向，并保留原业务事实与有效引用
        Prompt prompt = capturePrompt(chatModel);
        String system = prompt.getInstructions().get(0).getText();
        assertTrue(system.contains("以用户的优化方向为准"));
        assertTrue(system.contains("尽量只改涉及的部分"));
        assertTrue(system.contains("保留原文的业务事实"));
        assertTrue(system.contains("name 保持不变"));
        // 断言：用户消息带上优化方向与当前内容
        String user = prompt.getInstructions().get(1).getText();
        assertTrue(user.contains("任务：优化或改写当前的 SKILL.md"));
        assertTrue(user.contains("技能内已有文件：（无）"));
        assertTrue(user.contains("优化方向：\n更简洁"));
        assertTrue(user.contains("当前 SKILL.md：\n# 旧正文\n参见 reference/guide.md"));
        assertFalse(user.contains("需求："));
    }

    @Test
    public void testOptimizeSkillDraft_contentRequired() {
        // 断言：优化必须带非空的当前内容
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildOptimizeReqVO(1L, "更简洁", null)));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildOptimizeReqVO(1L, "更简洁", " \n ")));
        assertDoesNotThrow(() -> ValidationUtils.validate(buildOptimizeReqVO(1L, null, "# 正文")));
    }

    @Test
    public void testNormalizeDraft() {
        AiSkillDO skill = new AiSkillDO().setName("order-analysis").setDescription("订单\n统计");
        // 只去掉包裹整篇的围栏，正文内的代码块保留
        assertEquals("---\nname: order-analysis\ndescription: 订单统计\n---\n\n```bash\necho ok\n```\n",
                AiSkillServiceImpl.normalizeDraft(skill,
                        "```markdown\n---\nname: order-analysis\ndescription: 订单统计\n---\n\n```bash\necho ok\n```\n```"));
        // 没有包裹时，正文末尾的代码块不受影响
        assertEquals("---\nname: order-analysis\ndescription: 订单统计\n---\n\n```bash\necho ok\n```\n",
                AiSkillServiceImpl.normalizeDraft(skill, "---\nname: order-analysis\ndescription: 订单统计\n---\n\n```bash\necho ok\n```"));
        // 缺少头信息时补上，description 保持单行
        assertEquals("---\nname: order-analysis\ndescription: 订单 统计\n---\n\n# 正文\n",
                AiSkillServiceImpl.normalizeDraft(skill, "# 正文"));
        // 空内容、只有空围栏
        assertNull(AiSkillServiceImpl.normalizeDraft(skill, "  "));
        assertNull(AiSkillServiceImpl.normalizeDraft(skill, "```markdown\n```"));
    }

    @Test
    public void testGenerateSkillDraft_failed() {
        // mock 数据
        AiSkillDO skill = insertSkill("order-analysis", CommonStatusEnum.ENABLE.getStatus());
        AiSkillDO other = insertSkill("other-skill", CommonStatusEnum.ENABLE.getStatus(), OTHER_USER_ID, true);
        when(modelService.getRequiredDefaultModel(eq(AiModelTypeEnum.CHAT.getType()))).thenThrow(new IllegalStateException("无模型"));

        // 调用，并断言异常：模型失败
        assertServiceException(() -> skillService.generateSkillDraft(USER_ID, buildDraftReqVO(skill.getId(), null)),
                SKILL_DRAFT_FAIL);
        assertServiceException(() -> skillService.optimizeSkillDraft(USER_ID, buildOptimizeReqVO(skill.getId(), null, "# 旧正文")),
                SKILL_DRAFT_FAIL);
        // 调用，并断言异常：只有所有者可调用，公开的他人技能不行
        assertServiceException(() -> skillService.generateSkillDraft(USER_ID, buildDraftReqVO(other.getId(), null)),
                SKILL_NOT_OWNER);
        assertServiceException(() -> skillService.optimizeSkillDraft(USER_ID, buildOptimizeReqVO(other.getId(), null, "# 旧正文")),
                SKILL_NOT_OWNER);
    }

    // ========== 辅助方法 ==========

    private ChatModel mockChatModel(String text) {
        AiModelDO model = new AiModelDO().setId(7L).setModel("gpt-test").setPlatform(AiPlatformEnum.OPENAI.getPlatform());
        when(modelService.getRequiredDefaultModel(eq(AiModelTypeEnum.CHAT.getType()))).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(singletonList(new Generation(new AssistantMessage(text)))));
        when(modelService.getChatModel(eq(7L))).thenReturn(chatModel);
        return chatModel;
    }

    private static Prompt capturePrompt(ChatModel chatModel) {
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(captor.capture());
        return captor.getValue();
    }

    private void mockAgent(Long... skillIds) {
        when(agentService.getAgent(eq(AGENT_ID))).thenReturn(buildAgent(skillIds));
    }

    private static AiAgentDO buildAgent(Long... skillIds) {
        return new AiAgentDO().setId(AGENT_ID).setUserId(USER_ID).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSkillEnabled(true).setSkillIds(Arrays.asList(skillIds));
    }

    private static AiSkillSaveReqVO buildSaveReqVO(String name, String description) {
        AiSkillSaveReqVO reqVO = new AiSkillSaveReqVO();
        reqVO.setName(name);
        reqVO.setDescription(description);
        reqVO.setVersion("1.0.0");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static AiSkillDraftReqVO buildDraftReqVO(Long skillId, String requirement) {
        AiSkillDraftReqVO reqVO = new AiSkillDraftReqVO();
        reqVO.setSkillId(skillId);
        reqVO.setRequirement(requirement);
        return reqVO;
    }

    private static AiSkillDraftOptimizeReqVO buildOptimizeReqVO(Long skillId, String requirement, String content) {
        AiSkillDraftOptimizeReqVO reqVO = new AiSkillDraftOptimizeReqVO();
        reqVO.setSkillId(skillId);
        reqVO.setRequirement(requirement);
        reqVO.setContent(content);
        return reqVO;
    }

    /**
     * 只模拟 {@link AiSkillUtils#fetchGit} 的网络拉取，parseFiles 等其它静态方法仍走真实逻辑
     */
    private static MockedStatic<AiSkillUtils> mockFetchGit() {
        return mockStatic(AiSkillUtils.class, invocation -> "fetchGit".equals(invocation.getMethod().getName())
                ? null : invocation.callRealMethod());
    }

    private static byte[] buildZip(String... pathAndContent) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (int i = 0; i < pathAndContent.length; i += 2) {
                zip.putNextEntry(new ZipEntry(pathAndContent[i]));
                zip.write(pathAndContent[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private AiSkillDO insertSkill(String name, Integer status) {
        return insertSkill(name, status, USER_ID, false);
    }

    private AiSkillDO insertSkill(String name, Integer status, Long userId, Boolean publicStatus) {
        AiSkillDO skill = AiSkillDO.builder().name(name).description(name + " 的描述")
                .version("1.0.0").status(status).userId(userId).publicStatus(publicStatus).build();
        skillMapper.insert(skill);
        return skill;
    }

}
