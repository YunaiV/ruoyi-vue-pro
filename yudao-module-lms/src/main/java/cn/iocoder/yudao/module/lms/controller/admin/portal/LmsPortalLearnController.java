package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLearnRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonCompleteReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO @AI：/portal/learn ？分拆下吧。按照小模块；
@Tag(name = "管理后台 - LMS 学习中心课时学习")
@RestController
@RequestMapping("/lms/portal")
@Validated
public class LmsPortalLearnController {

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsHomeworkService homeworkService;
    @Resource
    private LmsCourseQaService courseQaService;

    // ========== 课时学习 ==========

    @GetMapping("/learn/get")
    @Operation(summary = "获得选课的学习信息")
    @Parameter(name = "id", description = "选课编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalLearnRespVO> getLearn(@RequestParam("id") Long id) {
        return success(learnService.getLearn(getLoginUserId(), id));
    }

    @GetMapping("/learn/get-lesson")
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

    @PostMapping("/learn/heartbeat")
    @Operation(summary = "上报音视频学习进度")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalHeartbeatRespVO> heartbeat(@Valid @RequestBody LmsPortalHeartbeatReqVO heartbeatReqVO) {
        return success(learnService.heartbeat(getLoginUserId(), heartbeatReqVO));
    }

    @PostMapping("/learn/complete")
    @Operation(summary = "申请课时完课", description = "只支持 PDF、图文与外链课时")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> completeLesson(@Valid @RequestBody LmsPortalLessonCompleteReqVO reqVO) {
        learnService.completeLesson(getLoginUserId(), reqVO.getEnrollmentId(), reqVO.getLessonId());
        return success(true);
    }

    // ========== 课时作业 ==========

    @GetMapping("/homework/get")
    @Operation(summary = "获得课时作业与历史提交")
    @Parameters({
            @Parameter(name = "id", description = "作业课时编号", required = true, example = "1024"),
            @Parameter(name = "enrollmentId", description = "选课编号", required = true, example = "1024")
    })
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalHomeworkRespVO> getHomework(@RequestParam("id") Long id,
                                                             @RequestParam("enrollmentId") Long enrollmentId) {
        return success(homeworkService.getMyHomework(getLoginUserId(), enrollmentId, id));
    }

    @PostMapping("/homework/submit")
    @Operation(summary = "提交作业")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> submitHomework(@Valid @RequestBody LmsPortalHomeworkSubmitReqVO submitReqVO) {
        return success(homeworkService.submitHomework(getLoginUserId(), submitReqVO));
    }

    // ========== 课程答疑 ==========

    @GetMapping("/qa/page")
    @Operation(summary = "获得课程答疑分页", description = "不包含已隐藏的提问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<PageResult<LmsCourseQaRespVO>> getQaPage(@Valid LmsPortalQaPageReqVO pageReqVO) {
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getPortalQaPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(courseQaService.buildQaList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/qa/create")
    @Operation(summary = "提问或追问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> createQuestion(@Valid @RequestBody LmsPortalQaCreateReqVO createReqVO) {
        return success(courseQaService.createQuestion(getLoginUserId(), createReqVO));
    }

    @DeleteMapping("/qa/delete")
    @Operation(summary = "删除本人未被回复的提问")
    @Parameter(name = "id", description = "提问编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> deleteQuestion(@RequestParam("id") Long id) {
        courseQaService.deleteQuestion(getLoginUserId(), id);
        return success(true);
    }

}
