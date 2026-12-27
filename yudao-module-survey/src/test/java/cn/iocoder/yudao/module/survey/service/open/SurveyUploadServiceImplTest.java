package cn.iocoder.yudao.module.survey.service.open;

import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.PUBLIC_UPLOAD_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.PUBLIC_VERSION_OUTDATED;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyUploadServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyUploadServiceImpl.class})
public class SurveyUploadServiceImplTest extends BaseRedisUnitTest {

    @Resource
    private SurveyUploadServiceImpl uploadService;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyFormService formService;
    @MockitoBean
    private FileApi fileApi;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect()).setAnonymous(false).setId(RandomUtil.randomLong(1, Integer.MAX_VALUE));
        when(versionService.getSchema(any(), any())).thenReturn(buildSchema());
        when(formService.getMaxUploadMb()).thenReturn(1);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testUploadFile_success() {
        // mock 方法：不指定存储目录
        when(fileApi.createFile(any(), any(), isNull(), any())).thenAnswer(invocation -> {
            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
            return "https://www.iocoder.cn/" + invocation.getArgument(1);
        });

        // 调用
        SurveyUploadRespVO respVO = uploadService.uploadFile(survey, null, "q_upload", buildFile("简历.PDF", 10));
        // 断言：保留原名，存储名由后端生成
        assertEquals("简历.PDF", respVO.getName());
        assertEquals(10L, respVO.getSize());
        assertTrue(respVO.getUrl().matches("https://www\\.iocoder\\.cn/[0-9a-f]{32}\\.pdf"));
    }

    @Test
    public void testUploadFile_anonymous() {
        // mock 方法：存储时不能带有登录身份，租户保持不变
        survey.setAnonymous(true);
        when(fileApi.createFile(any(), any(), any(), any())).thenAnswer(invocation -> {
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
            return "https://www.iocoder.cn/" + invocation.getArgument(1);
        });

        // 调用
        SurveyUploadRespVO respVO = uploadService.uploadFile(survey, null, "q_upload", buildFile("张三的简历.pdf", 10));
        // 断言：抹去原名，登录身份已还原
        assertTrue(respVO.getName().matches("[0-9a-f]{32}\\.pdf"));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    public void testUploadFile_oldVersion() {
        // mock 方法：题目只存在于打开时的旧版本，当前线上版本已删除
        Integer oldVersion = VERSION + 1;
        when(versionService.getSchema(eq(survey.getId()), eq(VERSION))).thenReturn(new SurveySchema());
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion))).thenReturn(buildUploadVersion(oldVersion));

        // 调用：带上旧版本号
        SurveyUploadRespVO respVO = uploadService.uploadFile(survey, oldVersion, "q_upload", buildFile("a.pdf", 10));
        // 断言
        assertEquals("a.pdf", respVO.getName());
        verify(fileApi).createFile(any(), any(), any(), any());

        // 调用，并断言异常：不带版本号时，仍按当前线上版本校验
        assertServiceException(() -> uploadService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 10)),
                PUBLIC_UPLOAD_INVALID, "题目不支持上传");
    }

    @Test
    public void testUploadFile_versionOutdated() {
        // 准备参数
        Integer oldVersion = VERSION + 1;

        // 调用，并断言异常：版本不存在
        assertVersionOutdated(oldVersion);

        // mock 方法：匿名口径已变化
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion)))
                .thenReturn(buildUploadVersion(oldVersion).setAnonymous(true));

        // 调用，并断言异常
        assertVersionOutdated(oldVersion);
        // 断言：没有存储文件
        verifyNoInteractions(fileApi);
    }

    private void assertVersionOutdated(Integer version) {
        assertServiceException(() -> uploadService.uploadFile(survey, version, "q_upload", buildFile("a.pdf", 10)),
                PUBLIC_VERSION_OUTDATED);
    }

    private SurveyVersionDO buildUploadVersion(Integer version) {
        return new SurveyVersionDO().setSurveyId(survey.getId()).setVersion(version).setAnonymous(false);
    }

    @Test
    public void testUploadFile_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> uploadService.uploadFile(survey, null, "q_name", buildFile("a.pdf", 10)),
                PUBLIC_UPLOAD_INVALID, "题目不支持上传");
        for (String name : new String[]{"a.html", "a.svg", "a.js", "a.jsp", "a.pdf.htm", "a"}) {
            assertServiceException(() -> uploadService.uploadFile(survey, null, "q_upload", buildFile(name, 10)),
                    PUBLIC_UPLOAD_INVALID, "不支持该文件类型");
        }
        assertServiceException(() -> uploadService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 0)),
                PUBLIC_UPLOAD_INVALID, "文件内容为空");
        assertServiceException(() -> uploadService.uploadFile(survey, null, "q_upload",
                        buildFile("a.pdf", 1024 * 1024 + 1)),
                PUBLIC_UPLOAD_INVALID, "单个文件不能超过 1 MB");
        verifyNoInteractions(fileApi);
    }

    private static MockMultipartFile buildFile(String name, int size) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[size]);
    }

}
