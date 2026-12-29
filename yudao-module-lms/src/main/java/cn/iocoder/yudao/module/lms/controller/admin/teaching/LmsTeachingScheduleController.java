package cn.iocoder.yudao.module.lms.controller.admin.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingReplayUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingScheduleRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSignTokenRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.bo.LmsSignTokenRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 授课安排")
@RestController
@RequestMapping("/lms/teaching/schedule")
@Validated
public class LmsTeachingScheduleController {

    /**
     * 签到二维码内容，格式为 LMS_SIGN:{排课编号}:{口令}
     */
    private static final String SIGN_QR_CONTENT = "LMS_SIGN:%d:%s";

    @Resource
    private LmsPlanAttendanceService attendanceService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsCourseService courseService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询授课安排分页", description = "默认只查询本人的场次")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:query')")
    public CommonResult<PageResult<LmsTeachingScheduleRespVO>> getTeachingSchedulePage(@Valid LmsTeachingSchedulePageReqVO pageReqVO) {
        PageResult<LmsPlanScheduleDO> pageResult = attendanceService.getTeachingSchedulePage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildScheduleList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/create-sign-token")
    @Operation(summary = "生成签到口令", description = "旧口令立即失效")
    @Parameter(name = "scheduleId", description = "排课编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:attendance')")
    public CommonResult<LmsTeachingSignTokenRespVO> createSignToken(@RequestParam("scheduleId") Long scheduleId) {
        LmsSignTokenRespBO signToken = attendanceService.createSignToken(scheduleId, getLoginUserId());
        return success(buildSignToken(scheduleId, signToken));
    }

    @GetMapping("/attendance-page")
    @Operation(summary = "查询场次考勤分页", description = "包含未签到的学员")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:query')")
    public CommonResult<PageResult<LmsTeachingAttendanceRespVO>> getAttendancePage(@Valid LmsTeachingAttendancePageReqVO pageReqVO) {
        PageResult<LmsPlanUserDO> pageResult = attendanceService.getAttendancePage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildAttendanceList(pageReqVO.getScheduleId(), pageResult.getList()), pageResult.getTotal()));
    }

    @PutMapping("/update-attendance")
    @Operation(summary = "更新考勤")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:attendance')")
    public CommonResult<Boolean> updateAttendance(@Valid @RequestBody LmsTeachingAttendanceUpdateReqVO updateReqVO) {
        attendanceService.updateAttendance(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-replay")
    @Operation(summary = "更新直播回放地址")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:playback')")
    public CommonResult<Boolean> updateReplay(@Valid @RequestBody LmsTeachingReplayUpdateReqVO updateReqVO) {
        attendanceService.updateReplay(updateReqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsTeachingScheduleRespVO> buildScheduleList(List<LmsPlanScheduleDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询计划与课程
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(list, LmsPlanScheduleDO::getPlanId));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(list, LmsPlanScheduleDO::getCourseId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsTeachingScheduleRespVO.class, schedule -> {
            MapUtils.findAndThen(planMap, schedule.getPlanId(), plan ->
                    schedule.setPlanName(plan.getName()).setPlanStatus(plan.getStatus()));
            MapUtils.findAndThen(courseMap, schedule.getCourseId(), course -> schedule.setCourseName(course.getName()));
        });
    }

    private static LmsTeachingSignTokenRespVO buildSignToken(Long scheduleId, LmsSignTokenRespBO signToken) {
        return new LmsTeachingSignTokenRespVO().setScheduleId(scheduleId)
                .setCode(signToken.getCode()).setExpireTime(signToken.getExpireTime())
                .setQrContent(String.format(SIGN_QR_CONTENT, scheduleId, signToken.getCode()));
    }

    private List<LmsTeachingAttendanceRespVO> buildAttendanceList(Long scheduleId, List<LmsPlanUserDO> planUsers) {
        if (CollUtil.isEmpty(planUsers)) {
            return Collections.emptyList();
        }
        // 1. 查询考勤、学员与部门
        Set<Long> userIds = convertSet(planUsers, LmsPlanUserDO::getUserId);
        Map<Long, LmsPlanAttendanceDO> attendanceMap = attendanceService.getAttendanceMap(scheduleId, userIds);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(planUsers, LmsPlanUserDO::getDeptId));
        // 2. 拼接数据；没有考勤记录表示未签到
        return convertList(planUsers, planUser -> {
            LmsPlanAttendanceDO attendance = attendanceMap.get(planUser.getUserId());
            LmsTeachingAttendanceRespVO respVO = attendance == null ? new LmsTeachingAttendanceRespVO()
                    : BeanUtils.toBean(attendance, LmsTeachingAttendanceRespVO.class);
            respVO.setUserId(planUser.getUserId()).setPlanUserStatus(planUser.getStatus());
            MapUtils.findAndThen(userMap, planUser.getUserId(), user -> respVO.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, planUser.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            return respVO;
        });
    }

}
