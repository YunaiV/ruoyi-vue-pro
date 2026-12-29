package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 培训计划排课")
@RestController
@RequestMapping("/lms/plan-schedule")
@Validated
public class LmsPlanScheduleController {

    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsCourseService courseService;

    @GetMapping("/list")
    @Operation(summary = "查询排课列表")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<List<LmsPlanScheduleRespVO>> getScheduleList(@Valid LmsPlanScheduleListReqVO listReqVO) {
        List<LmsPlanScheduleDO> list = scheduleService.getScheduleListByPlanId(listReqVO.getPlanId());
        return success(buildScheduleList(list));
    }

    @GetMapping("/get")
    @Operation(summary = "查询排课")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<LmsPlanScheduleRespVO> getSchedule(@RequestParam("id") Long id) {
        LmsPlanScheduleDO schedule = scheduleService.getSchedule(id);
        return success(BeanUtils.toBean(schedule, LmsPlanScheduleRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增排课")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Long> createSchedule(@Valid @RequestBody LmsPlanScheduleSaveReqVO createReqVO) {
        return success(scheduleService.createSchedule(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新排课")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updateSchedule(@Valid @RequestBody LmsPlanScheduleSaveReqVO updateReqVO) {
        scheduleService.updateSchedule(updateReqVO);
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "取消排课")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> cancelSchedule(@RequestParam("id") Long id) {
        scheduleService.cancelSchedule(id);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除排课")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> deleteSchedule(@RequestParam("id") Long id) {
        scheduleService.deleteSchedule(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPlanScheduleRespVO> buildScheduleList(List<LmsPlanScheduleDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询课程
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsPlanScheduleDO::getCourseId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanScheduleRespVO.class, schedule ->
                MapUtils.findAndThen(courseMap, schedule.getCourseId(), course -> schedule.setCourseName(course.getName())));
    }

}
