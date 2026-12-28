package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSaveRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeStateRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.take.ExamTakeSwitchReqVO;
import cn.iocoder.yudao.module.exam.service.answer.ExamTakeService;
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

// TODO @AI：为什么没有 portal 噢？
@Tag(name = "管理后台 - 考场")
@RestController
@RequestMapping("/exam/take")
@Validated
public class ExamTakeController {

    @Resource
    private ExamTakeService takeService;

    @PostMapping("/enter")
    @Operation(summary = "进入考场", description = "返回试题与已保存的作答，不包含答案与解析")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamTakeEnterRespVO> enterAnswer(@Valid @RequestBody ExamTakeEnterReqVO enterReqVO) {
        return success(takeService.enterAnswer(getLoginUserId(), enterReqVO, ServletUtils.getClientIP()));
    }

    @PutMapping("/save-answers")
    @Operation(summary = "保存作答")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 答题时频繁调用，且包含作答内容，不记录日志
    public CommonResult<ExamTakeSaveRespVO> saveAnswerList(@Valid @RequestBody ExamTakeSaveReqVO saveReqVO) {
        return success(takeService.saveAnswerList(getLoginUserId(), saveReqVO));
    }

    @PutMapping("/heartbeat")
    @Operation(summary = "考场心跳")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 前端会不断轮询该接口，记录日志没有意义
    public CommonResult<ExamTakeStateRespVO> heartbeat(@Valid @RequestBody ExamTakeBaseReqVO reqVO) {
        return success(takeService.heartbeat(getLoginUserId(), reqVO));
    }

    @PostMapping("/report-switch")
    @Operation(summary = "上报切屏")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(requestEnable = false) // 请求可能包含作答内容，不记录请求体
    public CommonResult<ExamTakeStateRespVO> reportSwitch(@Valid @RequestBody ExamTakeSwitchReqVO reqVO) {
        return success(takeService.reportSwitch(getLoginUserId(), reqVO, ServletUtils.getClientIP()));
    }

    @PostMapping("/submit")
    @Operation(summary = "交卷")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(requestEnable = false) // 请求可能包含作答内容，不记录请求体
    public CommonResult<ExamTakeStateRespVO> submitAnswer(@Valid @RequestBody ExamTakeSaveReqVO reqVO) {
        return success(takeService.submitAnswer(getLoginUserId(), reqVO));
    }

}
