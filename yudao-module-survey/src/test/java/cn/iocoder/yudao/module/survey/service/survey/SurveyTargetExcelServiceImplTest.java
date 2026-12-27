package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyTargetSheetRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyTargetExcelServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyTargetExcelServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyTargetExcelServiceImplTest extends BaseDbUnitTest {

    private static final List<String> HEADS = Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱");

    @Resource
    private SurveyTargetExcelServiceImpl targetExcelService;

    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyMapper surveyMapper;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect());
        surveyMapper.insert(survey);
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testGetImportTemplate() {
        assertEquals(HEADS, convertList(targetExcelService.getImportTemplate(OWNER_ID, survey.getId()).getHeads(),
                head -> head.get(0)));
    }

    @Test
    public void testImportTargetList() {
        // mock 数据：已填 1 次
        SurveyTargetDO exist = createTarget("13800000000", "旧姓名", 1);
        // 准备参数
        MockMultipartFile file = buildFile(HEADS,
                Arrays.asList(" 13800000000 ", "张三", ""),
                Arrays.asList("", "李四", "li@iocoder.cn"),
                Arrays.asList("A001", "王五", "abc"),
                Arrays.asList("A002", StrUtil.repeat('赵', 51), ""),
                Arrays.asList("13800000000", "", ""));

        // 调用：更新已有
        SurveyTargetImportRespVO respVO = targetExcelService.importTargetList(OWNER_ID, survey.getId(), true, file);
        // 断言：失败的行按 Excel 行号报错
        assertEquals(1, respVO.getCreateCount());
        assertEquals(1, respVO.getUpdateCount());
        assertEquals(0, respVO.getSkipCount());
        assertEquals(Arrays.asList(4, 5, 6),
                convertList(respVO.getFailures(), SurveyTargetImportRespVO.Failure::getRow));
        assertEquals("凭证已存在：13800000000", respVO.getFailures().get(2).getMessage());
        // 断言：更新不影响已提交次数
        SurveyTargetDO target = targetMapper.selectById(exist.getId());
        assertEquals("张三", target.getExtName());
        assertEquals(1, target.getSubmitCount());
        // 断言：自动生成凭证
        SurveyTargetDO codeTarget = targetMapper.selectOne(SurveyTargetDO::getExtName, "李四");
        assertEquals(12, codeTarget.getExtKey().length());

        // 调用：跳过已有
        respVO = targetExcelService.importTargetList(OWNER_ID, survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "王五", "")));
        // 断言
        assertEquals(1, respVO.getSkipCount());
        assertEquals("张三", targetMapper.selectById(exist.getId()).getExtName());
    }

    @Test
    public void testImportTargetList_upgradeAuto() {
        // mock 数据：已提交过，后被移出名单
        SurveyTargetDO exist = createTarget("13800000000", "旧姓名", 1);
        targetMapper.updateById(new SurveyTargetDO().setId(exist.getId())
                .setSource(SurveyTargetSourceEnum.AUTO.getSource()));

        // 调用
        SurveyTargetImportRespVO respVO = targetExcelService.importTargetList(OWNER_ID, survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "张三", "")));
        // 断言：按新增处理，恢复资格并保留已提交次数
        assertEquals(1, respVO.getCreateCount());
        assertEquals(0, respVO.getSkipCount());
        SurveyTargetDO target = targetMapper.selectById(exist.getId());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals("张三", target.getExtName());
        assertEquals(1, target.getSubmitCount());
    }

    @Test
    public void testImportTargetList_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> targetExcelService.importTargetList(OWNER_ID, survey.getId(), true,
                buildFile(HEADS)), TARGET_IMPORT_EMPTY);
        assertServiceException(() -> targetExcelService.importTargetList(OWNER_ID, survey.getId(), true,
                buildFile(Arrays.asList("姓名", "凭证"), Arrays.asList("张三", "13800000000"))),
                IMPORT_FILE_INVALID, "表头与模板不一致");
    }

    @Test
    public void testGetExportSheet() {
        // mock 数据
        createTarget("13800000000", "张三", 1);
        // 准备参数
        SurveyTargetPageReqVO reqVO = new SurveyTargetPageReqVO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType());

        // 调用
        SurveyTargetSheetRespBO sheet = targetExcelService.getExportSheet(OWNER_ID, reqVO);
        // 断言
        verify(permissionService).validatePermission(survey.getId(), OWNER_ID, SurveyPermissionLevelEnum.ADMIN);
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "", 1, "")),
                sheet.getRows());

        // 调用：匿名问卷不导出填写情况
        survey.setAnonymous(true);
        targetMapper.updateById(new SurveyTargetDO().setId(createTarget("13800000001", "李四", 1).getId())
                .setSource(SurveyTargetSourceEnum.AUTO.getSource()));
        sheet = targetExcelService.getExportSheet(OWNER_ID, reqVO);
        // 断言
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "")),
                sheet.getRows());

        // 调用，并断言异常
        assertServiceException(() -> targetExcelService.getExportSheet(OWNER_ID, reqVO.setFilled(true)),
                TARGET_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    private SurveyTargetDO createTarget(String extKey, String name, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType())
                .setSource(SurveyTargetSourceEnum.ASSIGNED.getSource())
                .setExtKey(extKey).setExtName(name)
                .setSubmitCount(submitCount);
        targetMapper.insert(target);
        return target;
    }

    @SafeVarargs
    private static MockMultipartFile buildFile(List<String>... rows) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream).sheet("填报对象").doWrite(Arrays.asList(rows));
        return new MockMultipartFile("file", "target.xlsx", null, outputStream.toByteArray());
    }

}
