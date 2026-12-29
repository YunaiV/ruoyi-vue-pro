package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeStateRespVO;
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

// TODO @AI：一些 controller 和 url 是不是要对齐噢。其它地方也是噢。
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
    public CommonResult<ExamTakeEnterRespVO> enterAnswer(@Valid @RequestBody ExamTakeEnterReqVO enterReqVO) {
        return success(answerService.enterAnswer(getLoginUserId(), enterReqVO));
    }

    @PutMapping("/save-answers")
    @Operation(summary = "保存作答")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 答题时频繁调用，且包含作答内容，不记录日志
    public CommonResult<ExamTakeStateRespVO> saveAnswerList(@Valid @RequestBody ExamTakeSaveReqVO saveReqVO) {
        return success(answerService.saveAnswerList(getLoginUserId(), saveReqVO));
    }

    @PutMapping("/heartbeat")
    @Operation(summary = "考场心跳")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 前端会不断轮询该接口，记录日志没有意义
    public CommonResult<ExamTakeStateRespVO> heartbeat(@Valid @RequestBody ExamTakeBaseReqVO reqVO) {
        return success(answerService.heartbeat(getLoginUserId(), reqVO));
    }

    @PostMapping("/report-switch")
    @Operation(summary = "上报切屏")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamTakeStateRespVO> reportSwitch(@Valid @RequestBody ExamTakeBaseReqVO reqVO) {
        return success(answerService.reportSwitch(getLoginUserId(), reqVO, ServletUtils.getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "交卷")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamTakeStateRespVO> submitAnswer(@Valid @RequestBody ExamTakeBaseReqVO reqVO) {
        return success(answerService.submitAnswer(getLoginUserId(), reqVO));
    }

}
