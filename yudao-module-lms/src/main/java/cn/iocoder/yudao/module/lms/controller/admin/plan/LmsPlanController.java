package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanIdReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 培训计划基本信息")
@RestController
@RequestMapping("/lms/plan")
@Validated
public class LmsPlanController {

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsCategoryService categoryService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/page")
    @Operation(summary = "查询培训计划分页")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<PageResult<LmsPlanRespVO>> getPlanPage(@Valid LmsPlanPageReqVO reqVO) {
        PageResult<LmsPlanDO> pageResult = planService.getPlanPage(reqVO);
        return success(new PageResult<>(buildPlanList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询培训计划")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<LmsPlanRespVO> getPlan(@RequestParam("id") Long id) {
        LmsPlanDO plan = planService.getPlan(id);
        return success(buildPlan(plan));
    }

    @PostMapping("/create")
    @Operation(summary = "新增培训计划")
    @PreAuthorize("@ss.hasPermission('lms:plan:create')")
    public CommonResult<Long> createPlan(@Valid @RequestBody LmsPlanSaveReqVO reqVO) {
        return success(planService.createPlan(reqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "更新培训计划")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updatePlan(@Valid @RequestBody LmsPlanSaveReqVO reqVO) {
        planService.updatePlan(reqVO);
        return success(true);
    }

    @PutMapping("/publish")
    @Operation(summary = "发布培训计划")
    @PreAuthorize("@ss.hasPermission('lms:plan:publish')")
    public CommonResult<Boolean> publishPlan(@Valid @RequestBody LmsPlanIdReqVO reqVO) {
        planService.publishPlan(reqVO.getId());
        return success(true);
    }

    @PutMapping("/finish")
    @Operation(summary = "结束培训计划")
    @PreAuthorize("@ss.hasPermission('lms:plan:publish')")
    public CommonResult<Boolean> finishPlan(@Valid @RequestBody LmsPlanIdReqVO reqVO) {
        planService.finishPlan(reqVO.getId());
        return success(true);
    }

    @PutMapping("/cancel")
    @Operation(summary = "取消培训计划")
    @PreAuthorize("@ss.hasPermission('lms:plan:publish')")
    public CommonResult<Boolean> cancelPlan(@Valid @RequestBody LmsPlanIdReqVO reqVO) {
        planService.cancelPlan(reqVO.getId());
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制培训计划", description = "仅复制基本信息与课程为草稿")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:create')")
    public CommonResult<Long> copyPlan(@RequestParam("id") Long id) {
        return success(planService.copyPlan(id, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除培训计划")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:delete')")
    public CommonResult<Boolean> deletePlan(@RequestParam("id") Long id) {
        planService.deletePlan(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private LmsPlanRespVO buildPlan(LmsPlanDO plan) {
        if (plan == null) {
            return null;
        }
        return buildPlanList(Collections.singletonList(plan)).get(0);
    }

    private List<LmsPlanRespVO> buildPlanList(List<LmsPlanDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询分类、负责人与协作者/助教、归属部门
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(convertSet(list, LmsPlanDO::getCategoryId));
        Set<Long> userIds = convertSet(list, LmsPlanDO::getOwnerUserId);
        userIds.addAll(convertSetByFlatMap(list, LmsPlanDO::getAssistantUserIds, Collection::stream));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(list, LmsPlanDO::getDeptId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanRespVO.class, plan -> {
            MapUtils.findAndThen(categoryMap, plan.getCategoryId(), category -> plan.setCategoryName(category.getName()));
            MapUtils.findAndThen(userMap, plan.getOwnerUserId(), user -> plan.setOwnerUserNickname(user.getNickname()));
            plan.setAssistantUserNicknames(convertList(plan.getAssistantUserIds(), assistantUserId -> {
                AdminUserRespDTO user = userMap.get(assistantUserId);
                return user != null ? user.getNickname() : null;
            }));
            MapUtils.findAndThen(deptMap, plan.getDeptId(), dept -> plan.setDeptName(dept.getName()));
        });
    }

}
