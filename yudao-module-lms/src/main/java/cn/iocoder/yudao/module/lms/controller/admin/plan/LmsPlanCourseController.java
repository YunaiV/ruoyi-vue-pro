package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 培训计划课程")
@RestController
@RequestMapping("/lms/plan-course")
@Validated
public class LmsPlanCourseController {

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsCourseService courseService;

    // TODO @AI：链式调用噢；
    @GetMapping("/list")
    @Operation(summary = "获得培训计划课程列表")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<List<LmsPlanCourseRespVO>> getPlanCourseList(@Valid LmsPlanCourseListReqVO listReqVO) {
        planService.validatePlanExists(listReqVO.getPlanId());
        List<LmsPlanCourseDO> list = planService.getPlanCourseList(Collections.singleton(listReqVO.getPlanId()));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsPlanCourseDO::getCourseId));
        return success(BeanUtils.toBean(list, LmsPlanCourseRespVO.class, planCourse ->
                MapUtils.findAndThen(courseMap, planCourse.getCourseId(), course -> {
                    planCourse.setCourseName(course.getName());
                    planCourse.setCourseStatus(course.getStatus());
                    planCourse.setLessonCount(course.getLessonCount());
                    planCourse.setCredit(course.getCredit());
                })));
    }

    @PostMapping("/save")
    @Operation(summary = "保存培训计划课程")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> savePlanCourseList(@Valid @RequestBody LmsPlanCourseSaveReqVO saveReqVO) {
        planService.savePlanCourseList(saveReqVO);
        return success(true);
    }

}
