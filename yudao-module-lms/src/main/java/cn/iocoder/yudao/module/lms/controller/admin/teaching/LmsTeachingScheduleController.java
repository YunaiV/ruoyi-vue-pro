package cn.iocoder.yudao.module.lms.controller.admin.teaching;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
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
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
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
    @Operation(summary = "获得授课安排分页", description = "默认只查询本人的场次")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:query')")
    public CommonResult<PageResult<LmsTeachingScheduleRespVO>> getTeachingSchedulePage(@Valid LmsTeachingSchedulePageReqVO pageReqVO) {
        PageResult<LmsPlanScheduleDO> pageResult = attendanceService.getTeachingSchedulePage(getLoginUserId(), pageReqVO);
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(pageResult.getList(), LmsPlanScheduleDO::getPlanId));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(pageResult.getList(), LmsPlanScheduleDO::getCourseId));
        return success(BeanUtils.toBean(pageResult, LmsTeachingScheduleRespVO.class, schedule -> {
            MapUtils.findAndThen(planMap, schedule.getPlanId(), plan -> {
                schedule.setPlanName(plan.getName());
                schedule.setPlanStatus(plan.getStatus());
            });
            MapUtils.findAndThen(courseMap, schedule.getCourseId(), course -> schedule.setCourseName(course.getName()));
        }));
    }

    @GetMapping("/sign-token")
    @Operation(summary = "生成签到口令", description = "旧口令立即失效")
    @Parameter(name = "scheduleId", description = "排课编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:attendance')")
    public CommonResult<LmsTeachingSignTokenRespVO> createSignToken(@RequestParam("scheduleId") Long scheduleId) {
        String code = attendanceService.createSignToken(getLoginUserId(), scheduleId);
        LmsTeachingSignTokenRespVO respVO = new LmsTeachingSignTokenRespVO();
        respVO.setScheduleId(scheduleId);
        respVO.setCode(code);
        respVO.setQrContent(String.format(SIGN_QR_CONTENT, scheduleId, code));
        respVO.setExpireTime(LocalDateTime.now().plus(LmsSignTokenRedisDAO.TOKEN_TIMEOUT));
        return success(respVO);
    }

    @GetMapping("/attendance-page")
    @Operation(summary = "获得场次考勤分页", description = "包含未签到的学员")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:query')")
    public CommonResult<PageResult<LmsTeachingAttendanceRespVO>> getAttendancePage(@Valid LmsTeachingAttendancePageReqVO pageReqVO) {
        // 1. 查询学员与考勤
        PageResult<LmsPlanUserDO> pageResult = attendanceService.getAttendancePage(getLoginUserId(), pageReqVO);
        Set<Long> userIds = convertSet(pageResult.getList(), LmsPlanUserDO::getUserId);
        Map<Long, LmsPlanAttendanceDO> attendanceMap = attendanceService.getAttendanceMap(pageReqVO.getScheduleId(), userIds);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = DataPermissionUtils.executeIgnore(
                () -> deptApi.getDeptMap(convertSet(pageResult.getList(), LmsPlanUserDO::getDeptId))); // 只用于展示部门名称

        // 2. 拼接数据；没有考勤记录表示未签到
        return success(new PageResult<>(convertList(pageResult.getList(), planUser -> {
            LmsPlanAttendanceDO attendance = attendanceMap.get(planUser.getUserId());
            LmsTeachingAttendanceRespVO respVO = attendance == null ? new LmsTeachingAttendanceRespVO()
                    : BeanUtils.toBean(attendance, LmsTeachingAttendanceRespVO.class);
            respVO.setUserId(planUser.getUserId());
            respVO.setPlanUserStatus(planUser.getStatus());
            MapUtils.findAndThen(userMap, planUser.getUserId(), user -> respVO.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, planUser.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
            return respVO;
        }), pageResult.getTotal()));
    }

    @PutMapping("/update-attendance")
    @Operation(summary = "修改考勤")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:attendance')")
    public CommonResult<Boolean> updateAttendance(@Valid @RequestBody LmsTeachingAttendanceUpdateReqVO updateReqVO) {
        attendanceService.updateAttendance(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @PutMapping("/update-replay")
    @Operation(summary = "修改直播回放地址")
    @PreAuthorize("@ss.hasPermission('lms:teaching-schedule:playback')")
    public CommonResult<Boolean> updateReplay(@Valid @RequestBody LmsTeachingReplayUpdateReqVO updateReqVO) {
        attendanceService.updateReplay(getLoginUserId(), updateReqVO);
        return success(true);
    }

}
