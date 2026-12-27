package cn.iocoder.yudao.module.survey.controller.admin.group;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 问卷分组")
@RestController
@RequestMapping("/survey/group")
@Validated
public class SurveyGroupController {

    @Resource
    private SurveyGroupService groupService;
    @Resource
    private SurveyService surveyService;

    @GetMapping("/list")
    @Operation(summary = "获得我的问卷分组列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<List<SurveyGroupRespVO>> getGroupList() {
        List<SurveyGroupDO> list = groupService.getGroupList(getLoginUserId());
        return success(buildGroupVOList(list));
    }

    @PostMapping("/create")
    @Operation(summary = "创建问卷分组")
    @PreAuthorize("@ss.hasPermission('survey:group:create')")
    public CommonResult<Long> createGroup(@Valid @RequestBody SurveyGroupSaveReqVO createReqVO) {
        return success(groupService.createGroup(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新问卷分组")
    @PreAuthorize("@ss.hasPermission('survey:group:update')")
    public CommonResult<Boolean> updateGroup(@Valid @RequestBody SurveyGroupSaveReqVO updateReqVO) {
        groupService.updateGroup(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除问卷分组")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:group:delete')")
    public CommonResult<Boolean> deleteGroup(@RequestParam("id") Long id) {
        groupService.deleteGroup(getLoginUserId(), id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<SurveyGroupRespVO> buildGroupVOList(List<SurveyGroupDO> list) {
        Map<Long, Integer> countMap = surveyService.getSurveyCountMapByOwnerId(getLoginUserId());
        return BeanUtils.toBean(list, SurveyGroupRespVO.class,
                vo -> vo.setSurveyCount(countMap.getOrDefault(vo.getId(), 0)));
    }

}
