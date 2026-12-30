package cn.iocoder.yudao.module.lms.controller.admin.study;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentIdReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentResetReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUpdateDeadlineReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUserSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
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

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 学习档案")
@RestController
@RequestMapping("/lms/enrollment")
@Validated
public class LmsEnrollmentController {

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsPlanService planService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询选课分页")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<PageResult<LmsEnrollmentRespVO>> getEnrollmentPage(@Valid LmsEnrollmentPageReqVO pageReqVO) {
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getEnrollmentPage(pageReqVO);
        return success(new PageResult<>(buildEnrollmentList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出学习档案 Excel")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportEnrollmentExcel(@Valid LmsEnrollmentPageReqVO pageReqVO, HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getEnrollmentPage(pageReqVO);
        List<LmsEnrollmentDO> list = pageResult.getList();
        ExcelUtils.write(response, "学习档案.xls", "数据", LmsEnrollmentRespVO.class, buildEnrollmentList(list));
    }

    // TODO @AI：按照 agents md 规范，需要有 get 前缀么？
    @GetMapping("/user-summary")
    @Operation(summary = "查询学员学习总览")
    @Parameter(name = "userId", description = "学员用户编号", required = true, example = "1")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<LmsEnrollmentUserSummaryRespVO> getEnrollmentUserSummary(@RequestParam("userId") Long userId) {
        LmsEnrollmentUserSummaryRespBO summary = enrollmentService.getEnrollmentUserSummary(userId);
        // 拼接学员与部门
        LmsEnrollmentUserSummaryRespVO respVO = BeanUtils.toBean(summary, LmsEnrollmentUserSummaryRespVO.class).setUserId(userId);
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (user != null) {
            respVO.setNickname(user.getNickname());
            DeptRespDTO dept = user.getDeptId() != null ? deptApi.getDept(user.getDeptId()) : null;
            respVO.setDeptName(dept != null ? dept.getName() : null);
        }
        return success(respVO);
    }

    @PutMapping("/withdraw")
    @Operation(summary = "自主选课退课")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Boolean> withdrawEnrollment(@Valid @RequestBody LmsEnrollmentIdReqVO reqVO) {
        enrollmentService.withdrawEnrollment(reqVO.getId());
        return success(true);
    }

    @PostMapping("/assign")
    @Operation(summary = "单课程批量指派学员")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Integer> assignCourseUsers(@Valid @RequestBody LmsEnrollmentAssignReqVO reqVO) {
        return success(enrollmentService.assignCourseUsers(reqVO));
    }

    @PutMapping("/update-deadline")
    @Operation(summary = "修改选课截止时间")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Boolean> updateEnrollmentDeadline(@Valid @RequestBody LmsEnrollmentUpdateDeadlineReqVO reqVO) {
        enrollmentService.updateEnrollmentDeadline(reqVO);
        return success(true);
    }

    @PutMapping("/reset")
    @Operation(summary = "批量重置选课学习记录")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Integer> resetEnrollments(@Valid @RequestBody LmsEnrollmentResetReqVO reqVO) {
        return success(enrollmentService.resetEnrollments(reqVO.getIds()));
    }

    // ========== VO 拼装 ==========

    private List<LmsEnrollmentRespVO> buildEnrollmentList(List<LmsEnrollmentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、计划、用户与部门
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(list, LmsEnrollmentDO::getPlanId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsEnrollmentDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, LmsEnrollmentDO::getDeptId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsEnrollmentRespVO.class, enrollment -> {
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course ->
                    enrollment.setCourseName(course.getName()).setLessonCount(course.getLessonCount()));
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> enrollment.setPlanName(plan.getName()));
            MapUtils.findAndThen(userMap, enrollment.getUserId(), user -> enrollment.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, enrollment.getDeptId(), dept -> enrollment.setDeptName(dept.getName()));
        });
    }

}
