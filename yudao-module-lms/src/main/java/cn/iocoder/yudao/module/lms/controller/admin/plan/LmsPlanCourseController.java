package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.hutool.core.collection.CollUtil;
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
import org.springframework.web.bind.annotation.PutMapping;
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

    @GetMapping("/list")
    @Operation(summary = "查询培训计划课程列表")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<List<LmsPlanCourseRespVO>> getPlanCourseList(@Valid LmsPlanCourseListReqVO listReqVO) {
        List<LmsPlanCourseDO> list = planService.getPlanCourseListByPlanId(listReqVO.getPlanId());
        return success(buildPlanCourseList(list));
    }

    @PutMapping("/update")
    @Operation(summary = "更新培训计划课程列表")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updatePlanCourseList(@Valid @RequestBody LmsPlanCourseSaveReqVO updateReqVO) {
        planService.updatePlanCourseList(updateReqVO);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPlanCourseRespVO> buildPlanCourseList(List<LmsPlanCourseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsPlanCourseDO::getCourseId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanCourseRespVO.class, planCourse ->
                MapUtils.findAndThen(courseMap, planCourse.getCourseId(), course -> planCourse
                        .setCourseName(course.getName()).setCourseStatus(course.getStatus())
                        .setLessonCount(course.getLessonCount())
                        .setCredit(course.getCredit())));
    }

}
