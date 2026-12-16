package cn.iocoder.yudao.module.ai1.service.skill;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.skill.AiSkillMapper;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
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
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SKILL_IMPORT_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SKILL_NOT_EXISTS;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSkillServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(AiSkillServiceImpl.class)
public class AiSkillServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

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

    @Test
    public void testImportSkillZipMy_overwriteExactName() throws IOException {
        // mock 数据：我有 Foo、foo；模拟 MySQL 默认排序规则，按名称查询时忽略大小写
        AiSkillDO upper = insertSkill("Foo", USER_ID, false);
        AiSkillDO lower = insertSkill("foo", USER_ID, false);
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
        AiSkillDO upper = insertSkill("Foo", USER_ID, false);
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
    public void testImportSkillZipMy_overwriteNotExistsWithoutUpdatePermission() throws IOException {
        // mock 数据：别人有同名技能，我没有
        AiSkillDO other = insertSkill("order-analysis", OTHER_USER_ID, false);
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
        AiSkillDO existing = insertSkill("order-analysis", USER_ID, false);
        byte[] zip = buildZip("SKILL.md", "---\nname: order-analysis\ndescription: 新的简介\n---\n");

        // 调用，并断言异常：覆盖已有技能需要更新权限
        assertServiceException(() -> skillService.importSkillZipMy(zip, USER_ID, true, false), FORBIDDEN);
        // 断言：技能与文件都没有变化
        assertEquals("order-analysis 的描述", skillMapper.selectById(existing.getId()).getDescription());
        assertEquals(1L, skillMapper.selectCount());
        verifyNoInteractions(skillFileService);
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
            // 断言：技能落库；返回没有导入的文件
            AiSkillDO skill = skillMapper.selectById(result.getId());
            assertEquals("sql-daily-report", skill.getName());
            assertEquals("1.2.0", skill.getVersion());
            assertEquals(USER_ID, skill.getUserId());
            assertEquals(2, result.getFileCount());
            assertEquals(1, result.getSkippedCount());
            assertEquals(singletonList("scripts/run_sql.py"), result.getSkippedPaths());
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
    public void testValidateSkillReadable() {
        // mock 数据
        AiSkillDO mine = insertSkill("mine", USER_ID, false);
        AiSkillDO otherPrivate = insertSkill("other-private", OTHER_USER_ID, false);

        // 调用：本人可读，拥有审核权限的管理员可读全部
        assertNotNull(skillService.validateSkillReadable(mine.getId(), USER_ID, false));
        assertNotNull(skillService.validateSkillReadable(otherPrivate.getId(), USER_ID, true));
        // 调用，并断言异常：他人私有按不存在处理
        assertServiceException(() -> skillService.validateSkillReadable(otherPrivate.getId(), USER_ID, false), SKILL_NOT_EXISTS);
    }

    // ========== 辅助方法 ==========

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

    private AiSkillDO insertSkill(String name, Long userId, Boolean publicStatus) {
        AiSkillDO skill = AiSkillDO.builder().name(name).description(name + " 的描述").version("1.0.0")
                .status(CommonStatusEnum.ENABLE.getStatus()).userId(userId).publicStatus(publicStatus).build();
        skillMapper.insert(skill);
        return skill;
    }

}
