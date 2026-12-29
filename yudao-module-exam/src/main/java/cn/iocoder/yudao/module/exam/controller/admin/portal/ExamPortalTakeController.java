package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamPortalTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamPortalTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamPortalTakeEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamPortalTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamPortalTakeStateRespVO;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO DONE @AI：一些 controller 和 url 是不是要对齐噢。其它地方也是噢。；已核对 18 个 Controller：类名、包名、@RequestMapping 均符合 backend.md（portal 为 ExamPortal<Biz>Controller + /exam/portal/<biz>）保持不变；
// 批量保存作答 /save-answers 改为 /save-answer-list，试卷 /get-rule-stock-list 按 BE-ROUTE-020 改为 /rule-stock-list，portal VO 统一改为 ExamPortalTake* / ExamPortalPractice* / ExamPortalUserQuestion* 前缀（对齐 HrmPortal*），前端 API 与类型同步，权限不变
@Tag(name = "管理后台 - 考生端的考场")
@RestController
@RequestMapping("/exam/portal/take")
@Validated
public class ExamPortalTakeController {

    @Resource
    private ExamAnswerService answerService;

    @PostMapping("/enter")
    @Operation(summary = "进入考场", description = "返回试题与已保存的作答，不包含答案与解析")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalTakeEnterRespVO> enterAnswer(@Valid @RequestBody ExamPortalTakeEnterReqVO enterReqVO) {
        return success(answerService.enterAnswer(getLoginUserId(), enterReqVO));
    }

    @PutMapping("/save-answer-list")
    @Operation(summary = "保存作答")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 答题时频繁调用，且包含作答内容，不记录日志
    public CommonResult<ExamPortalTakeStateRespVO> saveAnswerList(@Valid @RequestBody ExamPortalTakeSaveReqVO saveReqVO) {
        return success(answerService.saveAnswerList(getLoginUserId(), saveReqVO));
    }

    @PutMapping("/heartbeat")
    @Operation(summary = "考场心跳")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 前端会不断轮询该接口，记录日志没有意义
    public CommonResult<ExamPortalTakeStateRespVO> heartbeat(@Valid @RequestBody ExamPortalTakeBaseReqVO reqVO) {
        return success(answerService.heartbeat(getLoginUserId(), reqVO));
    }

    @PostMapping("/report-switch")
    @Operation(summary = "上报切屏")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalTakeStateRespVO> reportSwitch(@Valid @RequestBody ExamPortalTakeBaseReqVO reqVO) {
        return success(answerService.reportSwitch(getLoginUserId(), reqVO, ServletUtils.getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "交卷")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalTakeStateRespVO> submitAnswer(@Valid @RequestBody ExamPortalTakeBaseReqVO reqVO) {
        return success(answerService.submitAnswer(getLoginUserId(), reqVO));
    }

}
