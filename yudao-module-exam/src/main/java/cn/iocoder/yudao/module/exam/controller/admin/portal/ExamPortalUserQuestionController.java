package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalUserQuestionRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 个人题本")
@RestController
@RequestMapping("/exam/portal/user-question")
@Validated
public class ExamPortalUserQuestionController {

    @Resource
    private ExamUserQuestionService userQuestionService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamBankService bankService;

    @GetMapping("/page")
    @Operation(summary = "查询个人题本分页", description = "按错题、收藏筛选；包含题干、答案与解析")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-user-question:query', 'exam:portal-favorite:query')")
    public CommonResult<PageResult<ExamPortalUserQuestionRespVO>> getUserQuestionPage(
            @Valid ExamPortalUserQuestionPageReqVO pageReqVO) {
        PageResult<ExamUserQuestionDO> pageResult = userQuestionService.getUserQuestionPage(
                pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildUserQuestionList(pageResult.getList()), pageResult.getTotal()));
    }

    @PutMapping("/update-favorite")
    @Operation(summary = "更新收藏")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @Parameter(name = "favorite", description = "是否收藏", required = true, example = "true")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query', "
            + "'exam:portal-favorite:query')")
    public CommonResult<Boolean> updateFavorite(@RequestParam("questionId") Long questionId,
                                                @RequestParam("favorite") Boolean favorite) {
        userQuestionService.updateFavorite(questionId, favorite, getLoginUserId());
        return success(true);
    }

    @PutMapping("/remove-wrong")
    @Operation(summary = "移出错题")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-user-question:query')")
    public CommonResult<Boolean> removeWrongQuestion(@RequestParam("questionId") Long questionId) {
        userQuestionService.removeWrongQuestion(questionId, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<ExamPortalUserQuestionRespVO> buildUserQuestionList(List<ExamUserQuestionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(list, ExamUserQuestionDO::getQuestionId));
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(convertSet(list, ExamUserQuestionDO::getBankId));
        // 错题来自考试、且考试答案未公布时，不返回答案与解析
        Map<Long, Boolean> answerVisibleMap = userQuestionService.getAnswerVisibleMap(list);
        Integer wrongRemoveStreak = userQuestionService.getWrongRemoveRightStreak();
        return convertList(list, userQuestion -> {
            ExamPortalUserQuestionRespVO respVO = BeanUtils.toBean(userQuestion, ExamPortalUserQuestionRespVO.class)
                    .setWrongRemoveStreak(wrongRemoveStreak);
            MapUtils.findAndThen(bankMap, userQuestion.getBankId(), bank -> respVO.setBankName(bank.getName()));
            ExamQuestionDO question = questionMap.get(userQuestion.getQuestionId());
            if (question == null) {
                return respVO;
            }
            respVO.setStemText(ExamHtmlUtils.toSummary(question.getStem()))
                    .setStem(question.getStem()).setMediaConfig(question.getMediaConfig())
                    .setOptions(question.getOptions());
            if (answerVisibleMap.getOrDefault(userQuestion.getId(), false)) {
                respVO.setStandardAnswer(question.getStandardAnswer()).setAnalysis(question.getAnalysis());
            }
            return respVO;
        });
    }

}
