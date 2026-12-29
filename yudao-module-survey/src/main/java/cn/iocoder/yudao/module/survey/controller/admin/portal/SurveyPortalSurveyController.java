package cn.iocoder.yudao.module.survey.controller.admin.portal;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalRespVO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyPortalRespBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertPage;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 员工自助 - 我的问卷")
@RestController
@RequestMapping("/survey/portal/survey")
@Validated
public class SurveyPortalSurveyController {

    @Resource
    private SurveyService surveyService;

    @GetMapping("/todo-page")
    @Operation(summary = "查询待填问卷分页")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<PageResult<SurveyPortalRespVO>> getTodoPage(@Valid PageParam pageReqVO) {
        PageResult<SurveyPortalRespBO> pageResult = surveyService.getTodoSurveyPage(pageReqVO, getLoginUserId());
        // 查询条件已保证可填写
        return success(convertPage(pageResult, survey -> buildSurveyVO(survey, true)));
    }

    @GetMapping("/done-page")
    @Operation(summary = "查询已填问卷分页")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<PageResult<SurveyPortalRespVO>> getDonePage(@Valid PageParam pageReqVO) {
        PageResult<SurveyPortalRespBO> pageResult = surveyService.getDoneSurveyPage(pageReqVO, getLoginUserId());
        return success(convertPage(pageResult, survey -> buildSurveyVO(survey, canSubmit(survey))));
    }

    // ========== VO 拼装 ==========

    /**
     * 构建我的问卷，匿名问卷不返回最近提交时间
     */
    private static SurveyPortalRespVO buildSurveyVO(SurveyPortalRespBO survey, boolean canSubmit) {
        SurveyPortalRespVO respVO = BeanUtils.toBean(survey, SurveyPortalRespVO.class).setCanSubmit(canSubmit);
        return Boolean.TRUE.equals(survey.getAnonymous()) ? respVO.setLastSubmitTime(null) : respVO;
    }

    /**
     * 是否可继续填写，口径与待填列表的查询条件一致
     */
    private static boolean canSubmit(SurveyPortalRespBO survey) {
        LocalDateTime now = LocalDateTime.now();
        return SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())
                && SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())
                && (!SurveyRespondentScopeEnum.SPECIFIED.getScope().equals(survey.getRespondentScope())
                || SurveyRespondentSourceEnum.ASSIGNED.getSource().equals(survey.getSource()))
                && (survey.getStartTime() == null || !survey.getStartTime().isAfter(now))
                && (survey.getEndTime() == null || survey.getEndTime().isAfter(now))
                && (survey.getPerRespondentLimit() == null || survey.getSubmitCount() < survey.getPerRespondentLimit())
                && (survey.getMaxAnswerCount() == 0 || survey.getAnswerCount() < survey.getMaxAnswerCount());
    }

}
