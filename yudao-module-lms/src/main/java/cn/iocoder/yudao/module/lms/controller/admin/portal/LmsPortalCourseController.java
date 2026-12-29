package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCourseRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

// TODO DONE @AI：/portal/learn ？分拆下吧。按照小模块；原 LmsPortalStudyController 已拆为 course、plan、cert、credit 四个 Controller，前缀落到类级 @RequestMapping，接口地址不变
@Tag(name = "管理后台 - LMS 学习中心我的课程")
@RestController
@RequestMapping("/lms/portal/course")
@Validated
public class LmsPortalCourseController {

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsFavoriteService favoriteService;

    @GetMapping("/page")
    @Operation(summary = "获得我的课程分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-course:query')")
    public CommonResult<PageResult<LmsPortalMyCourseRespVO>> getMyCoursePage(@Valid LmsPortalMyCoursePageReqVO pageReqVO) {
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getMyEnrollmentPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildMyCourseList(pageResult.getList()), pageResult.getTotal()));
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalMyCourseRespVO> buildMyCourseList(List<LmsEnrollmentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程、计划与收藏
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(list, LmsEnrollmentDO::getPlanId));
        Set<Long> favoriteIds = favoriteService.getFavoriteCourseIds(getLoginUserId());
        // 2. 拼接数据
        return convertList(list, enrollment -> {
            LmsPortalMyCourseRespVO respVO = BeanUtils.toBean(enrollment, LmsPortalMyCourseRespVO.class)
                    .setEnrollmentId(enrollment.getId())
                    .setFavorite(favoriteIds.contains(enrollment.getCourseId()));
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course -> respVO.setCourseName(course.getName())
                    .setCoverUrl(course.getCoverUrl())
                    .setLessonCount(course.getLessonCount()));
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> respVO.setPlanName(plan.getName()));
            return respVO;
        });
    }

}
