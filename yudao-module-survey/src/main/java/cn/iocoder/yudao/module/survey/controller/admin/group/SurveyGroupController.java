package cn.iocoder.yudao.module.survey.controller.admin.group;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupListReqVO;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - SURVEY 问卷分组")
@RestController
@RequestMapping("/survey/group")
@Validated
public class SurveyGroupController {

    @Resource
    private SurveyGroupService groupService;
    @Resource
    private SurveyService surveyService;

    @GetMapping("/list")
    @Operation(summary = "查询问卷分组列表")
    @PreAuthorize("@ss.hasPermission('survey:group:query')")
    public CommonResult<List<SurveyGroupRespVO>> getGroupList(@Valid SurveyGroupListReqVO listReqVO) {
        List<SurveyGroupDO> list = groupService.getGroupList(listReqVO);
        return success(buildGroupVOList(list));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询问卷分组精简列表", description = "只包含编号、上级、名称与排序，主要用于前端的下拉选项")
    public CommonResult<List<SurveyGroupRespVO>> getSimpleGroupList() {
        List<SurveyGroupDO> list = groupService.getGroupList(new SurveyGroupListReqVO());
        return success(convertList(list, group -> new SurveyGroupRespVO().setId(group.getId())
                .setParentId(group.getParentId()).setName(group.getName()).setSort(group.getSort())));
    }

    @GetMapping("/get")
    @Operation(summary = "查询问卷分组")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:group:query')")
    public CommonResult<SurveyGroupRespVO> getGroup(@RequestParam("id") Long id) {
        SurveyGroupDO group = groupService.getGroup(id);
        if (group == null) {
            return success(null);
        }
        return success(BeanUtils.toBean(group, SurveyGroupRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "新增问卷分组")
    @PreAuthorize("@ss.hasPermission('survey:group:create')")
    public CommonResult<Long> createGroup(@Valid @RequestBody SurveyGroupSaveReqVO createReqVO) {
        return success(groupService.createGroup(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新问卷分组")
    @PreAuthorize("@ss.hasPermission('survey:group:update')")
    public CommonResult<Boolean> updateGroup(@Valid @RequestBody SurveyGroupSaveReqVO updateReqVO) {
        groupService.updateGroup(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除问卷分组")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:group:delete')")
    public CommonResult<Boolean> deleteGroup(@RequestParam("id") Long id) {
        groupService.deleteGroup(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<SurveyGroupRespVO> buildGroupVOList(List<SurveyGroupDO> list) {
        Map<Long, Integer> countMap = surveyService.getSurveyCountMapByGroupId();
        return BeanUtils.toBean(list, SurveyGroupRespVO.class,
                vo -> vo.setSurveyCount(countMap.getOrDefault(vo.getId(), 0)));
    }

}
