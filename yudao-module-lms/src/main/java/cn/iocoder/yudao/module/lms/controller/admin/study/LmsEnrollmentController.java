package cn.iocoder.yudao.module.lms.controller.admin.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentFunnelReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentFunnelRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentIdReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentMatrixPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentMatrixRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentResetReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRiskPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRiskRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUpdateDeadlineReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUserSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentFunnelRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentMatrixRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentRiskRespBO;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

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
    private LmsCourseChapterService courseChapterService;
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

    @GetMapping("/matrix-page")
    @Operation(summary = "查询部门学习进度矩阵分页")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<LmsEnrollmentMatrixRespVO> getEnrollmentMatrixPage(@Valid LmsEnrollmentMatrixPageReqVO pageReqVO) {
        LmsEnrollmentMatrixRespBO matrix = enrollmentService.getEnrollmentMatrixPage(pageReqVO);
        return success(buildEnrollmentMatrix(matrix));
    }

    @GetMapping("/export-matrix-excel")
    @Operation(summary = "导出部门学习进度矩阵 Excel")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportEnrollmentMatrixExcel(@Valid LmsEnrollmentMatrixPageReqVO pageReqVO,
                                            HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        LmsEnrollmentMatrixRespVO matrix = buildEnrollmentMatrix(enrollmentService.getEnrollmentMatrixPage(pageReqVO));
        // 1. 动态表头：固定列，以及每门课程一列
        List<List<String>> head = new ArrayList<>(Arrays.asList(Collections.singletonList("学员"),
                Collections.singletonList("部门"), Collections.singletonList("已选课程数"),
                Collections.singletonList("已完课程数"), Collections.singletonList("平均进度")));
        matrix.getCourses().forEach(course -> head.add(Collections.singletonList(course.getName())));
        // 2. 行数据：未选课的课程填「未选课」
        List<List<Object>> data = convertList(matrix.getList(), row -> {
            List<Object> line = new ArrayList<>(Arrays.asList(StrUtil.nullToEmpty(row.getNickname()),
                    StrUtil.nullToEmpty(row.getDeptName()), row.getEnrolledCourseCount(), row.getFinishedCourseCount(),
                    row.getAvgProgress().stripTrailingZeros().toPlainString() + "%"));
            matrix.getCourses().forEach(course -> {
                LmsEnrollmentMatrixRespVO.Cell cell = row.getCourseProgressMap().get(course.getId());
                line.add(cell == null ? "未选课" : cell.getProgress().stripTrailingZeros().toPlainString()
                        + "% (" + cell.getFinishedLessonCount() + "/" + cell.getLessonCount() + ")");
            });
            return line;
        });
        ExcelUtils.write(response, "部门学习进度矩阵.xls", "进度矩阵", head, data);
    }

    // TODO @AI：按照 agents md 规范，需要有 get 前缀么？
    @GetMapping("/funnel")
    @Operation(summary = "查询完课转化漏斗与逐课时流失分布")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<LmsEnrollmentFunnelRespVO> getEnrollmentFunnel(@Valid LmsEnrollmentFunnelReqVO reqVO) {
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(reqVO);
        return success(buildEnrollmentFunnel(funnel, reqVO.getCourseId()));
    }

    @GetMapping("/risk-page")
    @Operation(summary = "查询静默与风险学员分页")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<PageResult<LmsEnrollmentRiskRespVO>> getEnrollmentRiskPage(@Valid LmsEnrollmentRiskPageReqVO pageReqVO) {
        PageResult<LmsEnrollmentRiskRespBO> pageResult = enrollmentService.getEnrollmentRiskPage(pageReqVO);
        return success(new PageResult<>(buildEnrollmentRiskList(pageResult.getList()), pageResult.getTotal()));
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

    @PutMapping("/sign-off")
    @Operation(summary = "讲师当面签字核验", description = "课程开启讲师签字核验且学员已完成全部课时后可核验；重复核验直接返回")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Boolean> signOffEnrollment(@Valid @RequestBody LmsEnrollmentIdReqVO reqVO) {
        enrollmentService.signOffEnrollment(reqVO.getId(), getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsEnrollmentRespVO> buildEnrollmentList(List<LmsEnrollmentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、计划、用户与部门；学员与签字核验人合并为一次查询
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(list, LmsEnrollmentDO::getPlanId));
        Set<Long> userIds = convertSet(list, LmsEnrollmentDO::getUserId);
        userIds.addAll(convertSet(list, LmsEnrollmentDO::getSignOffUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, LmsEnrollmentDO::getDeptId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsEnrollmentRespVO.class, enrollment -> {
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course ->
                    enrollment.setCourseName(course.getName()).setLessonCount(course.getLessonCount())
                            .setRequireAcknowledgement(course.getRequireAcknowledgement())
                            .setRequireSignOff(course.getRequireSignOff()));
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> enrollment.setPlanName(plan.getName()));
            MapUtils.findAndThen(userMap, enrollment.getUserId(), user -> enrollment.setNickname(user.getNickname()));
            MapUtils.findAndThen(userMap, enrollment.getSignOffUserId(), user -> enrollment.setSignOffUserNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, enrollment.getDeptId(), dept -> enrollment.setDeptName(dept.getName()));
        });
    }

    private LmsEnrollmentMatrixRespVO buildEnrollmentMatrix(LmsEnrollmentMatrixRespBO matrix) {
        // 1. 课程列
        List<LmsEnrollmentMatrixRespVO.Course> courses = convertList(matrix.getCourses(), course ->
                new LmsEnrollmentMatrixRespVO.Course().setId(course.getId()).setName(course.getName())
                        .setLessonCount(course.getLessonCount()));
        Map<Long, LmsCourseDO> courseMap = convertMap(matrix.getCourses(), LmsCourseDO::getId);
        // 2. 学员行：批量查询部门，逐行拼接课程学习进度
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(matrix.getList(), LmsEnrollmentMatrixRespBO.Row::getDeptId));
        List<LmsEnrollmentMatrixRespVO.Row> rows = convertList(matrix.getList(), row -> {
            Map<Long, LmsEnrollmentMatrixRespVO.Cell> cellMap = new HashMap<>();
            row.getEnrollmentMap().forEach((courseId, enrollment) -> {
                LmsEnrollmentMatrixRespVO.Cell cell = new LmsEnrollmentMatrixRespVO.Cell().setEnrollmentId(enrollment.getId())
                        .setStatus(enrollment.getStatus()).setProgress(enrollment.getProgress())
                        .setFinishedLessonCount(enrollment.getFinishedLessonCount());
                MapUtils.findAndThen(courseMap, courseId, course -> cell.setLessonCount(course.getLessonCount()));
                cellMap.put(courseId, cell);
            });
            LmsEnrollmentMatrixRespVO.Row respRow = new LmsEnrollmentMatrixRespVO.Row().setUserId(row.getUserId())
                    .setNickname(row.getNickname()).setEnrolledCourseCount(row.getEnrolledCourseCount())
                    .setFinishedCourseCount(row.getFinishedCourseCount()).setAvgProgress(row.getAvgProgress())
                    .setCourseProgressMap(cellMap);
            MapUtils.findAndThen(deptMap, row.getDeptId(), dept -> respRow.setDeptName(dept.getName()));
            return respRow;
        });
        return new LmsEnrollmentMatrixRespVO().setCourses(courses).setList(rows).setTotal(matrix.getTotal());
    }

    private LmsEnrollmentFunnelRespVO buildEnrollmentFunnel(LmsEnrollmentFunnelRespBO funnel, Long courseId) {
        LmsEnrollmentFunnelRespVO respVO = BeanUtils.toBean(funnel, LmsEnrollmentFunnelRespVO.class);
        // 1. 逐课时流失：拼接章节名称
        Map<Long, LmsCourseChapterDO> chapterMap = CollUtil.isEmpty(funnel.getLessonDropoffs()) ? Collections.emptyMap()
                : convertMap(courseChapterService.getChapterListByCourseId(courseId), LmsCourseChapterDO::getId);
        respVO.setLessonDropoffs(convertList(funnel.getLessonDropoffs(), dropoff -> {
            LmsEnrollmentFunnelRespVO.LessonDropoff lessonDropoff = BeanUtils.toBean(dropoff, LmsEnrollmentFunnelRespVO.LessonDropoff.class);
            MapUtils.findAndThen(chapterMap, dropoff.getChapterId(), chapter -> lessonDropoff.setChapterName(chapter.getName()));
            return lessonDropoff;
        }));
        // 2. 计划内逐课程完课：拼接课程名称
        Map<Long, LmsCourseDO> courseMap = CollUtil.isEmpty(funnel.getCourseDropoffs()) ? Collections.emptyMap()
                : courseService.getCourseMap(convertSet(funnel.getCourseDropoffs(), LmsEnrollmentFunnelRespBO.CourseDropoff::getCourseId));
        respVO.setCourseDropoffs(BeanUtils.toBean(funnel.getCourseDropoffs(), LmsEnrollmentFunnelRespVO.CourseDropoff.class,
                courseDropoff -> MapUtils.findAndThen(courseMap, courseDropoff.getCourseId(),
                        course -> courseDropoff.setCourseName(course.getName()))));
        return respVO;
    }

    private List<LmsEnrollmentRiskRespVO> buildEnrollmentRiskList(List<LmsEnrollmentRiskRespBO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、计划、学员与部门
        List<LmsEnrollmentDO> enrollments = convertList(list, LmsEnrollmentRiskRespBO::getEnrollment);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(enrollments, LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(enrollments, LmsEnrollmentDO::getPlanId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(enrollments, LmsEnrollmentDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(enrollments, LmsEnrollmentDO::getDeptId));
        // 2. 拼接数据
        return convertList(list, risk -> {
            LmsEnrollmentDO enrollment = risk.getEnrollment();
            LmsEnrollmentRiskRespVO respVO = BeanUtils.toBean(enrollment, LmsEnrollmentRiskRespVO.class)
                    .setInactiveDays(risk.getInactiveDays()).setRiskTypes(risk.getRiskTypes());
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course ->
                    respVO.setCourseName(course.getName()).setLessonCount(course.getLessonCount()));
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> respVO.setPlanName(plan.getName()));
            MapUtils.findAndThen(userMap, enrollment.getUserId(), user -> respVO.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, enrollment.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            return respVO;
        });
    }

}
