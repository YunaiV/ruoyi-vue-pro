package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SURVEY_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyController} 的单元测试类；只验证 Controller 自身的权限顺序与异常转换
 *
 * @author 芋道源码
 */
// TODO @AI：controller 不写单测呢；
public class SurveyControllerTest extends BaseMockitoUnitTest {

    private static final Long SURVEY_ID = 1024L;

    @InjectMocks
    private SurveyController surveyController;

    @Mock
    private SurveyService surveyService;
    @Mock
    private SurveyPermissionService permissionService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @Test
    public void testImportExcelQuestions_noPermission() {
        // 准备参数
        MultipartFile file = mock(MultipartFile.class);
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(SURVEY_ID), any())).thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> surveyController.importExcelQuestions(SURVEY_ID, file), SURVEY_NO_PERMISSION);
        // 断言：没有读取文件
        verifyNoInteractions(file, surveyService);
    }

    @Test
    public void testImportExcelQuestions_fileInvalid() {
        // 准备参数：文件头为 xlsx，内容已损坏
        MultipartFile file = new MockMultipartFile("file", "题目.xlsx", null, new byte[]{'P', 'K', 3, 4, 1, 2, 3, 4});

        // 调用，并断言异常
        assertServiceException(() -> surveyController.importExcelQuestions(SURVEY_ID, file),
                IMPORT_FILE_INVALID, "不是有效的 Excel 文件");
        // 断言
        verifyNoInteractions(surveyService);
    }

    @Test
    public void testGenerateByAi_createPermission() {
        // 准备参数：新建问卷，没有编号
        SurveyAiGenerateReqVO reqVO = new SurveyAiGenerateReqVO().setPrompt("设计一份顾客满意度问卷");

        // 调用，并断言异常：没有创建权限
        assertServiceException(() -> surveyController.generateByAi(reqVO), FORBIDDEN);
        // 断言：没有调用生成
        verifyNoInteractions(surveyService);

        // mock 方法：拥有创建权限
        SurveyAiGenerateRespVO respVO = new SurveyAiGenerateRespVO();
        when(securityFrameworkService.hasPermission("survey:survey:create")).thenReturn(true);
        when(surveyService.generateByAi(eq(reqVO), any())).thenReturn(respVO);

        // 调用
        CommonResult<SurveyAiGenerateRespVO> result = surveyController.generateByAi(reqVO);
        // 断言
        assertSame(respVO, result.getData());
    }

    @Test
    public void testGenerateByAi_surveyId() {
        // 准备参数：已有问卷，由 Service 校验问卷的编辑权限
        SurveyAiGenerateReqVO reqVO = new SurveyAiGenerateReqVO().setId(SURVEY_ID).setPrompt("设计一份顾客满意度问卷");

        // 调用
        surveyController.generateByAi(reqVO);
        // 断言
        verify(surveyService).generateByAi(eq(reqVO), any());
        verifyNoInteractions(securityFrameworkService);
    }

}
