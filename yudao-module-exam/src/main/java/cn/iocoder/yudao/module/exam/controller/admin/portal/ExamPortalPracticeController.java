package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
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

@Tag(name = "管理后台 - EXAM 考试中心 - 刷题")
@RestController
@RequestMapping("/exam/portal/practice")
@Validated
public class ExamPortalPracticeController {

    @Resource
    private ExamPracticeService practiceService;

    @GetMapping("/bank-list")
    @Operation(summary = "查询对本人开放刷题的题库列表")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query')")
    public CommonResult<List<ExamPortalPracticeBankRespVO>> getPracticeBankList() {
        return success(practiceService.getPracticeBankList(getLoginUserId()));
    }

    @PostMapping("/start")
    @Operation(summary = "开始刷题")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query')")
    public CommonResult<ExamPortalPracticeStartRespVO> startPractice(@Valid @RequestBody ExamPortalPracticeStartReqVO startReqVO) {
        return success(practiceService.startPractice(startReqVO, getLoginUserId()));
    }

    @GetMapping("/get-question")
    @Operation(summary = "查询刷题的试题", description = "不包含答案与解析")
    @Parameter(name = "questionId", description = "试题编号", required = true, example = "1024")
    @Parameter(name = "mode", description = "模式，参见 ExamPracticeModeEnum 枚举", required = true, example = "1")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query')")
    public CommonResult<ExamPortalPracticeQuestionRespVO> getPracticeQuestion(
            @RequestParam("questionId") Long questionId, @RequestParam("mode") Integer mode) {
        return success(practiceService.getPracticeQuestion(questionId, mode, getLoginUserId()));
    }

    @PostMapping("/answer")
    @Operation(summary = "刷题作答", description = "返回判分结果、答案与解析")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query')")
    public CommonResult<ExamPortalPracticeAnswerRespVO> answerPractice(
            @Valid @RequestBody ExamPortalPracticeAnswerReqVO answerReqVO) {
        return success(practiceService.answerPractice(answerReqVO, getLoginUserId()));
    }

    @PutMapping("/self-judge")
    @Operation(summary = "简答题自评")
    @PreAuthorize("@ss.hasAnyPermissions('exam:portal-practice:query', 'exam:portal-user-question:query')")
    public CommonResult<ExamPortalPracticeAnswerRespVO> selfJudgePractice(
            @Valid @RequestBody ExamPortalPracticeSelfJudgeReqVO judgeReqVO) {
        return success(practiceService.selfJudgePractice(judgeReqVO, getLoginUserId()));
    }

}
