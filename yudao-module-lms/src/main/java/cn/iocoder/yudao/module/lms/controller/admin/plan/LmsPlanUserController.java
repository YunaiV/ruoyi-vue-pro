package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserQuitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserUrgeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 培训计划学员")
@RestController
@RequestMapping("/lms/plan-user")
@Validated
public class LmsPlanUserController {

    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanService planService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "获得培训计划学员分页")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<PageResult<LmsPlanUserRespVO>> getPlanUserPage(@Valid LmsPlanUserPageReqVO pageReqVO) {
        planService.validatePlanExists(pageReqVO.getPlanId());
        PageResult<LmsPlanUserDO> pageResult = planUserService.getPlanUserPage(pageReqVO);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(pageResult.getList(), LmsPlanUserDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = DataPermissionUtils.executeIgnore(
                () -> deptApi.getDeptMap(convertSet(pageResult.getList(), LmsPlanUserDO::getDeptId))); // 只用于展示部门名称
        return success(BeanUtils.toBean(pageResult, LmsPlanUserRespVO.class, planUser -> {
            MapUtils.findAndThen(userMap, planUser.getUserId(), user -> planUser.setNickname(user.getNickname()));
            MapUtils.findAndThen(deptMap, planUser.getDeptId(), dept -> planUser.setDeptName(dept.getName()));
        }));
    }

    @PostMapping("/assign")
    @Operation(summary = "指派学员")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Integer> assignPlanUsers(@Valid @RequestBody LmsPlanUserAssignReqVO assignReqVO) {
        return success(planUserService.assignPlanUsers(assignReqVO));
    }

    @PutMapping("/quit")
    @Operation(summary = "学员退班")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> quitPlanUser(@Valid @RequestBody LmsPlanUserQuitReqVO quitReqVO) {
        planUserService.quitPlanUser(quitReqVO);
        return success(true);
    }

    @PostMapping("/urge")
    @Operation(summary = "站内信催学")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Integer> urgePlanUsers(@Valid @RequestBody LmsPlanUserUrgeReqVO urgeReqVO) {
        return success(planUserService.urgePlanUsers(urgeReqVO));
    }

}
