package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStartRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStatRespVO;
import cn.iocoder.yudao.module.exam.service.practice.ExamPracticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO @AI：这个到底 portal/ 还是 portal- 是不是好了 portal
@Tag(name = "管理后台 - 考生端的刷题")
@RestController
@RequestMapping("/exam/practice")
@Validated
public class ExamPracticeController {

    @Resource
    private ExamPracticeService practiceService;

    @GetMapping("/get-stat")
    @Operation(summary = "查询刷题统计", description = "包含近 90 天的每日刷题数")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamPracticeStatRespVO> getPracticeStat() {
        return success(practiceService.getPracticeStat(getLoginUserId()));
    }

    @GetMapping("/bank-list")
    @Operation(summary = "查询对本人开放刷题的题库列表")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<List<ExamPracticeBankRespVO>> getPracticeBankList() {
        return success(practiceService.getPracticeBankList(getLoginUserId()));
    }

    @PostMapping("/start")
    @Operation(summary = "开始刷题")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamPracticeStartRespVO> startPractice(@Valid @RequestBody ExamPracticeStartReqVO startReqVO) {
        return success(practiceService.startPractice(getLoginUserId(), startReqVO));
    }

    @GetMapping("/get-question")
    @Operation(summary = "查询刷题的试题", description = "不包含答案与解析")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @Parameter(name = "mode", description = "模式，参见 ExamPracticeModeEnum 枚举", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamPracticeQuestionRespVO> getPracticeQuestion(
            @RequestParam("questionId") Long questionId, @RequestParam("mode") Integer mode) {
        return success(practiceService.getPracticeQuestion(getLoginUserId(), questionId, mode));
    }

    @PostMapping("/answer")
    @Operation(summary = "刷题作答", description = "返回判分结果、答案与解析")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamPracticeAnswerRespVO> answerPractice(
            @Valid @RequestBody ExamPracticeAnswerReqVO answerReqVO) {
        return success(practiceService.answerPractice(getLoginUserId(), answerReqVO));
    }

    @PutMapping("/self-judge")
    @Operation(summary = "简答题自评")
    @PreAuthorize("@ss.hasPermission('exam:portal-practice:query')")
    public CommonResult<ExamPracticeAnswerRespVO> selfJudgePractice(
            @Valid @RequestBody ExamPracticeSelfJudgeReqVO judgeReqVO) {
        return success(practiceService.selfJudgePractice(getLoginUserId(), judgeReqVO));
    }

}
