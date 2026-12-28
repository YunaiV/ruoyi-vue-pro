package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamOverviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalPreCheckRespVO;
import cn.iocoder.yudao.module.exam.service.answer.ExamPortalExamService;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeService;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO DONE @AI：这个到底 portal/ 还是 portal-
@Tag(name = "管理后台 - 考生端的我的考试")
@RestController
@RequestMapping("/exam/portal/exam")
@Validated
public class ExamPortalExamController {

    @Resource
    private ExamPortalExamService portalExamService;
    @Resource
    private ExamTakeService takeService;

    @GetMapping("/get-overview")
    @Operation(summary = "查询我的考试概览")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalExamOverviewRespVO> getExamOverview() {
        return success(portalExamService.getExamOverview(getLoginUserId()));
    }

    @GetMapping("/get-pre-check")
    @Operation(summary = "查询考前确认信息")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalPreCheckRespVO> getPreCheck(@RequestParam("examinationId") Long examinationId) {
        return success(portalExamService.getPreCheck(examinationId, getLoginUserId()));
    }

    @PostMapping("/start-answer")
    @Operation(summary = "开考", description = "返回答卷编号；已有答题中的答卷时，直接返回")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(requestEnable = false) // 请求包含考场口令，不记录日志
    public CommonResult<Long> startAnswer(@Valid @RequestBody ExamPortalAnswerStartReqVO startReqVO) {
        return success(takeService.startAnswer(getLoginUserId(), startReqVO, ServletUtils.getClientIP()));
    }

    @GetMapping("/answer-page")
    @Operation(summary = "查询我的历史答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<PageResult<ExamPortalAnswerRespVO>> getAnswerPage(@Valid PageParam pageParam) {
        return success(portalExamService.getAnswerPage(pageParam, getLoginUserId()));
    }

    @GetMapping("/get-answer-detail")
    @Operation(summary = "查询我的答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerDetailRespVO> getAnswerDetail(@RequestParam("id") Long id) {
        return success(portalExamService.getAnswerDetail(id, getLoginUserId()));
    }

}
