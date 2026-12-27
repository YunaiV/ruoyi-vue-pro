package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyBackupBO;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyImportExportServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyImportExportServiceImplTest extends BaseMockitoUnitTest {

    private static final Long SURVEY_ID = 1024L;

    @InjectMocks
    private SurveyImportExportServiceImpl importExportService;

    @Mock
    private SurveyService surveyService;
    @Mock
    private SurveyPermissionService permissionService;

    @Test
    public void testBackup_exportThenImport() {
        // mock 数据
        SurveyDO survey = buildSurvey().setId(SURVEY_ID).setTags(Arrays.asList("客户", "年度")).setMaxAnswerCount(100)
                .setStartTime(LocalDateTime.of(2026, 1, 1, 8, 0))
                .setCollect(new SurveyDO.Collect().setPassword("pwd-secret").setResultMessage("感谢")
                        .setResultType(SurveyResultTypeEnum.THANKS.getType()))
                .setChannels(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("公众号")))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setSecret("hook-secret")))
                .setPublicQueries(Collections.singletonList(
                        new SurveyDO.PublicQuery().setQueryCode("queryCode").setPassword("query-secret")));
        when(permissionService.validatePermission(eq(SURVEY_ID), eq(OWNER_ID), eq(SurveyPermissionLevelEnum.WRITE)))
                .thenReturn(survey);

        // 调用：导出
        String json = JsonUtils.toJsonString(importExportService.getBackup(OWNER_ID, SURVEY_ID));
        // 断言：不含密码、密钥、推送与公开查询
        SurveyBackupBO backup = JsonUtils.parseObject(json, SurveyBackupBO.class);
        assertEquals("yudao-survey", backup.getFormat());
        assertEquals(2, backup.getFormatVersion());
        assertFalse(json.contains("secret"));
        assertFalse(json.contains("queryCode"));

        // mock 方法
        when(surveyService.createSurvey(eq(OTHER_USER_ID), any(SurveyDO.class))).thenReturn(2048L);

        // 调用，并断言：导入
        assertEquals(2048L, importExportService.importBackup(OTHER_USER_ID, buildJsonFile(json), 10L));
        // 断言：基础信息、内容与设置保留
        SurveyDO imported = getCreateSurvey(OTHER_USER_ID);
        assertEquals("满意度调查", imported.getTitle());
        assertEquals(Arrays.asList("客户", "年度"), imported.getTags());
        assertEquals(100, imported.getMaxAnswerCount());
        assertEquals(LocalDateTime.of(2026, 1, 1, 8, 0), imported.getStartTime());
        assertEquals(10L, imported.getGroupId());
        assertEquals(survey.getContent(), imported.getContent());
        assertEquals("感谢", imported.getCollect().getResultMessage());
        assertEquals(survey.getChannels(), imported.getChannels());
    }

    @Test
    public void testImportBackup_default() {
        // 准备参数：访问模式不存在；起止时间颠倒；标签重复、超长
        String json = "{\"format\":\"yudao-survey\",\"formatVersion\":2,"
                + "\"survey\":{\"title\":\"问卷\",\"accessMode\":99,\"maxAnswerCount\":-1,"
                + "\"tags\":[\"客户\",\" 客户 \",\"" + StrUtil.repeat('长', 21) + "\"],"
                + "\"startTime\":1767225600000,\"endTime\":1767139200000},\"content\":{\"questions\":[]}}";

        // 调用
        importExportService.importBackup(OWNER_ID, buildJsonFile(json), null);
        // 断言：不合法的恢复默认
        SurveyDO survey = getCreateSurvey(OWNER_ID);
        assertEquals(SurveyAccessModeEnum.PUBLIC.getMode(), survey.getAccessMode());
        assertNull(survey.getTargetScope());
        assertNull(survey.getMaxAnswerCount());
        assertNull(survey.getStartTime());
        assertNull(survey.getEndTime());
        assertNull(survey.getGroupId());
        assertEquals(Arrays.asList("客户", StrUtil.repeat('长', 20)), survey.getTags());
    }

    @Test
    public void testImportBackup_channelsCleaned() {
        // 准备参数：渠道包含系统保留项和重复项
        String json = "{\"format\":\"yudao-survey\",\"formatVersion\":2,\"survey\":{\"title\":\"问卷\"},"
                + "\"content\":{\"questions\":[]},\"channels\":["
                + "{\"code\":\"default\",\"name\":\"默认\"},{\"code\":\"mail\",\"name\":\"邮件\"},"
                + "{\"code\":\"wechat\",\"name\":\"微信\"},{\"code\":\"wechat\",\"name\":\"微信二\"}]}";

        // 调用
        importExportService.importBackup(OWNER_ID, buildJsonFile(json), null);
        // 断言：去掉保留项，重复时保留第一个
        assertEquals(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("微信")),
                getCreateSurvey(OWNER_ID).getChannels());
    }

    @Test
    public void testImportBackup_invalid() {
        assertImportFail("not json", "不是有效的问卷备份");
        assertImportFail("{\"format\":\"other\",\"formatVersion\":2}", "不是有效的问卷备份");
        assertImportFail("{\"format\":\"yudao-survey\",\"formatVersion\":1}", "不支持该备份版本");
        assertImportFail("{\"format\":\"yudao-survey\",\"formatVersion\":2,\"survey\":{\"title\":\"问卷\"}}", "缺少问卷标题或内容");
        assertServiceException(() -> importExportService.importBackup(OWNER_ID,
                new MockMultipartFile("file", "survey.txt", null, new byte[]{1}), null), IMPORT_FILE_INVALID, "请上传 .json 文件");
        assertServiceException(() -> importExportService.importBackup(OWNER_ID, new MockMultipartFile("file", "survey.json",
                null, new byte[5 * 1024 * 1024 + 1]), null), IMPORT_FILE_INVALID, "不能超过 5 MB");
        verifyNoInteractions(surveyService);
    }

    private SurveyDO getCreateSurvey(Long userId) {
        ArgumentCaptor<SurveyDO> captor = ArgumentCaptor.forClass(SurveyDO.class);
        verify(surveyService).createSurvey(eq(userId), captor.capture());
        return captor.getValue();
    }

    private void assertImportFail(String json, String reason) {
        assertServiceException(() -> importExportService.importBackup(OWNER_ID, buildJsonFile(json), null),
                IMPORT_FILE_INVALID, reason);
    }

    private static MockMultipartFile buildJsonFile(String json) {
        return new MockMultipartFile("file", "survey.json", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void testImportQuestionList_template() {
        // 调用：直接导入下载的模板
        SurveyQuestionImportRespVO respVO = importExportService.importQuestionList(OWNER_ID, SURVEY_ID,
                buildExcelFile(importExportService.getQuestionImportTemplateList()));
        // 断言
        assertTrue(respVO.getErrors().isEmpty());
        assertEquals(Arrays.asList("radio", "scale", "matrix_radio", "input_textarea"),
                convertList(respVO.getQuestions(), SurveyQuestion::getType));
        SurveyQuestion radio = respVO.getQuestions().get(0);
        assertEquals(4, radio.getOptions().size());
        assertTrue(radio.getRequired());
        assertEquals(2, respVO.getQuestions().get(2).getRows().size());
        verify(permissionService).validatePermission(SURVEY_ID, OWNER_ID, SurveyPermissionLevelEnum.WRITE);
        verifyNoInteractions(surveyService);
    }

    @Test
    public void testImportQuestionList_rowErrors() {
        // 准备参数：第 2 行正确，第 3 行题型不存在，第 4 行必填有误，第 5 行最小值不是数字
        List<SurveyQuestionImportExcelVO> rows = new ArrayList<>();
        rows.add(new SurveyQuestionImportExcelVO().setTypeName("单行文本").setTitle("姓名"));
        rows.add(new SurveyQuestionImportExcelVO().setTypeName("不存在").setTitle("标题"));
        rows.add(new SurveyQuestionImportExcelVO().setTypeName("单行文本").setTitle("标题").setRequired("必填"));
        rows.add(new SurveyQuestionImportExcelVO().setTypeName("量表").setTitle("标题").setMin("一"));

        // 调用
        SurveyQuestionImportRespVO respVO = importExportService.importQuestionList(OWNER_ID, SURVEY_ID, buildExcelFile(rows));
        // 断言
        assertEquals(1, respVO.getQuestions().size());
        assertEquals("3:题型不支持：不存在;4:是否必填只能为「是」或「否」;5:最小值必须是数字",
                StrUtil.join(";", convertList(respVO.getErrors(), error -> error.getRow() + ":" + error.getMessage())));
    }

    @Test
    public void testImportQuestionList_invalidFile() {
        assertServiceException(() -> importExportService.importQuestionList(OWNER_ID, SURVEY_ID,
                new MockMultipartFile("file", "a.xlsx", null, new byte[]{1, 2, 3})),
                IMPORT_FILE_INVALID, "无法解析，请使用下载的模板填写");
        List<SurveyQuestionImportExcelVO> rows = Collections.nCopies(201,
                new SurveyQuestionImportExcelVO().setTypeName("单行文本").setTitle("姓名"));
        assertServiceException(() -> importExportService.importQuestionList(OWNER_ID, SURVEY_ID, buildExcelFile(rows)),
                IMPORT_FILE_INVALID, "单次最多导入 200 行");
    }

    private static MockMultipartFile buildExcelFile(List<SurveyQuestionImportExcelVO> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FesodSheet.write(out, SurveyQuestionImportExcelVO.class).sheet("题目").doWrite(rows);
        return new MockMultipartFile("file", "questions.xlsx", null, out.toByteArray());
    }

}
