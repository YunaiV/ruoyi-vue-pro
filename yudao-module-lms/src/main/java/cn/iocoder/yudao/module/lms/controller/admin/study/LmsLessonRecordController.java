package cn.iocoder.yudao.module.lms.controller.admin.study;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordResetReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 课时学习记录")
@RestController
@RequestMapping("/lms/lesson-record")
@Validated
public class LmsLessonRecordController {

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsPlanService planService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询课时观看记录分页")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<PageResult<LmsLessonRecordRespVO>> getLessonRecordPage(@Valid LmsLessonRecordPageReqVO pageReqVO) {
        PageResult<LmsLessonRecordDO> pageResult = learnService.getLessonRecordPage(pageReqVO);
        return success(new PageResult<>(buildLessonRecordPageList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/list")
    @Operation(summary = "查询选课的课时学习明细", description = "包含还没有学习的课时")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:query')")
    public CommonResult<List<LmsLessonRecordRespVO>> getLessonRecordList(@Valid LmsLessonRecordListReqVO listReqVO) {
        List<LmsCourseLessonDO> lessons = learnService.getLessonListByEnrollmentId(listReqVO.getEnrollmentId());
        List<LmsLessonRecordDO> records = learnService.getLessonRecordListByEnrollmentId(listReqVO.getEnrollmentId());
        return success(buildLessonRecordList(lessons, records));
    }

    @PutMapping("/verify")
    @Operation(summary = "人工核销课时")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:verify')")
    public CommonResult<Boolean> verifyLessonRecord(@Valid @RequestBody LmsLessonRecordVerifyReqVO verifyReqVO) {
        learnService.verifyLessonRecord(verifyReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/reset")
    @Operation(summary = "重置单课时学习记录")
    @PreAuthorize("@ss.hasPermission('lms:study-archive:update')")
    public CommonResult<Boolean> resetLessonRecord(@Valid @RequestBody LmsLessonRecordResetReqVO reqVO) {
        learnService.resetLessonRecord(reqVO);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsLessonRecordRespVO> buildLessonRecordList(List<LmsCourseLessonDO> lessons, List<LmsLessonRecordDO> records) {
        if (CollUtil.isEmpty(lessons)) {
            return Collections.emptyList();
        }
        // 1. 查询核销人
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(records, LmsLessonRecordDO::getLessonId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(records, LmsLessonRecordDO::getVerifyUserId));
        // 2. 按大纲顺序拼接数据；还没有学习的课时，学习进度为 0
        return convertList(lessons, lesson -> {
            LmsLessonRecordDO record = recordMap.get(lesson.getId());
            LmsLessonRecordRespVO respVO = record != null ? BeanUtils.toBean(record, LmsLessonRecordRespVO.class)
                    : new LmsLessonRecordRespVO().setDuration(lesson.getDuration()).setEffectiveDuration(0)
                            .setMaxWatchedPosition(0).setLastPosition(0)
                            .setProgress(BigDecimal.ZERO).setFinished(false);
            respVO.setLessonId(lesson.getId()).setLessonName(lesson.getName()).setType(lesson.getType());
            MapUtils.findAndThen(userMap, respVO.getVerifyUserId(), user -> respVO.setVerifyUserNickname(user.getNickname()));
            return respVO;
        });
    }

    private List<LmsLessonRecordRespVO> buildLessonRecordPageList(List<LmsLessonRecordDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询学员与核销人、部门、课程、课时与计划
        Set<Long> userIds = convertSet(list, LmsLessonRecordDO::getUserId);
        userIds.addAll(convertSet(list, LmsLessonRecordDO::getVerifyUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsLessonRecordDO::getCourseId));
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(list, LmsLessonRecordDO::getLessonId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(list, LmsLessonRecordDO::getPlanId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsLessonRecordRespVO.class, respVO -> {
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> {
                respVO.setNickname(user.getNickname());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            });
            MapUtils.findAndThen(userMap, respVO.getVerifyUserId(), user -> respVO.setVerifyUserNickname(user.getNickname()));
            MapUtils.findAndThen(courseMap, respVO.getCourseId(), course -> respVO.setCourseName(course.getName()));
            MapUtils.findAndThen(lessonMap, respVO.getLessonId(), lesson -> respVO.setLessonName(lesson.getName())
                    .setType(lesson.getType()));
            MapUtils.findAndThen(planMap, respVO.getPlanId(), plan -> respVO.setPlanName(plan.getName()));
        });
    }

}
