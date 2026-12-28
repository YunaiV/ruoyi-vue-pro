package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLearnRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonCompleteReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonRespVO;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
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

// TODO DONE @AI：/portal/learn ？分拆下吧。按照小模块；已拆为 learn、homework、qa 三个 Controller，前缀落到类级 @RequestMapping，接口地址不变
@Tag(name = "管理后台 - LMS 学习中心课时学习")
@RestController
@RequestMapping("/lms/portal/learn")
@Validated
public class LmsPortalLearnController {

    @Resource
    private LmsLearnService learnService;

    @GetMapping("/get")
    @Operation(summary = "获得选课的学习信息")
    @Parameter(name = "id", description = "选课编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalLearnRespVO> getLearn(@RequestParam("id") Long id) {
        return success(learnService.getLearn(getLoginUserId(), id));
    }

    @GetMapping("/get-lesson")
    @Operation(summary = "获得课时详情")
    @Parameters({
            @Parameter(name = "enrollmentId", description = "选课编号", required = true, example = "1024"),
            @Parameter(name = "lessonId", description = "课时编号", required = true, example = "1024")
    })
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalLessonRespVO> getLesson(@RequestParam("enrollmentId") Long enrollmentId,
                                                         @RequestParam("lessonId") Long lessonId) {
        return success(learnService.getLesson(getLoginUserId(), enrollmentId, lessonId));
    }

    @PostMapping("/heartbeat")
    @Operation(summary = "上报音视频学习进度")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalHeartbeatRespVO> heartbeat(@Valid @RequestBody LmsPortalHeartbeatReqVO heartbeatReqVO) {
        return success(learnService.heartbeat(getLoginUserId(), heartbeatReqVO));
    }

    @PostMapping("/complete")
    @Operation(summary = "申请课时完课", description = "只支持 PDF、图文与外链课时")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> completeLesson(@Valid @RequestBody LmsPortalLessonCompleteReqVO reqVO) {
        learnService.completeLesson(getLoginUserId(), reqVO.getEnrollmentId(), reqVO.getLessonId());
        return success(true);
    }

}
