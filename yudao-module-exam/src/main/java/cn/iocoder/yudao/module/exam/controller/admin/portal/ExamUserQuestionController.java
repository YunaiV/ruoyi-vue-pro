package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamUserQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamUserQuestionRespVO;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO @AI：这个到底 portal/ 还是 portal- 是不是好了 portal
@Tag(name = "管理后台 - 考生端的个人题本")
@RestController
@RequestMapping("/exam/user-question")
@Validated
public class ExamUserQuestionController {

    @Resource
    private ExamUserQuestionService userQuestionService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamBankService bankService;

    @GetMapping("/page")
    @Operation(summary = "查询个人题本分页", description = "按错题、收藏筛选")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<PageResult<ExamUserQuestionRespVO>> getUserQuestionPage(
            @Valid ExamUserQuestionPageReqVO pageReqVO) {
        PageResult<ExamUserQuestionDO> pageResult = userQuestionService.getUserQuestionPage(
                pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildUserQuestionList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询个人题本", description = "只能查询本人题本中的试题，包含答案与解析")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamUserQuestionRespVO> getUserQuestion(@RequestParam("questionId") Long questionId) {
        ExamUserQuestionDO userQuestion = userQuestionService.getUserQuestion(getLoginUserId(), questionId);
        if (userQuestion == null) {
            return success(null);
        }
        ExamUserQuestionRespVO respVO = buildUserQuestionList(Collections.singletonList(userQuestion)).get(0);
        ExamQuestionDO question = questionService.getQuestion(questionId);
        if (question != null) {
            respVO.setStem(question.getStem()).setOptions(question.getOptions());
            // 错题来自考试、且考试答案未公布时，不返回答案与解析
            if (userQuestionService.isAnswerVisible(userQuestion)) {
                respVO.setStandardAnswer(question.getStandardAnswer()).setAnalysis(question.getAnalysis());
            }
        }
        return success(respVO);
    }

    @PutMapping("/update-favorite")
    @Operation(summary = "更新收藏")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @Parameter(name = "favorite", description = "是否收藏", required = true, example = "true")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<Boolean> updateFavorite(@RequestParam("questionId") Long questionId,
                                                @RequestParam("favorite") Boolean favorite) {
        userQuestionService.updateFavorite(getLoginUserId(), questionId, favorite);
        return success(true);
    }

    @PutMapping("/remove-wrong")
    @Operation(summary = "移出错题")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<Boolean> removeWrongQuestion(@RequestParam("questionId") Long questionId) {
        userQuestionService.removeWrongQuestion(getLoginUserId(), questionId);
        return success(true);
    }

    private List<ExamUserQuestionRespVO> buildUserQuestionList(List<ExamUserQuestionDO> list) {
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                convertSet(list, ExamUserQuestionDO::getQuestionId));
        Map<Long, ExamBankDO> bankMap = bankService.getBankMap(convertSet(list, ExamUserQuestionDO::getBankId));
        return BeanUtils.toBean(list, ExamUserQuestionRespVO.class, userQuestion -> {
            MapUtils.findAndThen(questionMap, userQuestion.getQuestionId(),
                    question -> userQuestion.setStemText(ExamHtmlUtils.toSummary(question.getStem())));
            MapUtils.findAndThen(bankMap, userQuestion.getBankId(),
                    bank -> userQuestion.setBankName(bank.getName()));
        });
    }

}
