package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.MapUtils.findAndThen;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷协作者")
@RestController
@RequestMapping("/survey/permission")
@Validated
public class SurveyPermissionController {

    @Resource
    private SurveyPermissionService permissionService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/list")
    @Operation(summary = "查询问卷的协作者列表")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:permission:manage')")
    public CommonResult<List<SurveyPermissionRespVO>> getPermissionList(@RequestParam("surveyId") Long surveyId) {
        List<SurveyPermissionDO> list = permissionService.getPermissionListBySurveyId(surveyId, getLoginUserId());
        return success(buildPermissionVOList(list));
    }

    @PostMapping("/create-list")
    @Operation(summary = "批量添加协作者")
    @PreAuthorize("@ss.hasPermission('survey:permission:manage')")
    public CommonResult<Boolean> createPermissionList(@Valid @RequestBody SurveyPermissionCreateListReqVO createReqVO) {
        permissionService.createPermissionList(createReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update")
    @Operation(summary = "更新协作者的权限级别")
    @PreAuthorize("@ss.hasPermission('survey:permission:manage')")
    public CommonResult<Boolean> updatePermission(@Valid @RequestBody SurveyPermissionUpdateReqVO updateReqVO) {
        permissionService.updatePermission(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "移除协作者")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:permission:manage')")
    public CommonResult<Boolean> deletePermission(@RequestParam("id") Long id) {
        permissionService.deletePermission(id, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<SurveyPermissionRespVO> buildPermissionVOList(List<SurveyPermissionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, SurveyPermissionDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        return BeanUtils.toBean(list, SurveyPermissionRespVO.class, vo ->
                findAndThen(userMap, vo.getUserId(), user -> {
                    vo.setNickname(user.getNickname());
                    findAndThen(deptMap, user.getDeptId(), dept -> vo.setDeptName(dept.getName()));
                }));
    }

}
