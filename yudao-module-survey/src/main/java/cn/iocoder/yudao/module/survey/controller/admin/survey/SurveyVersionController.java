package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.version.SurveyVersionRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷版本")
@RestController
@RequestMapping("/survey/version")
@Validated
public class SurveyVersionController {

    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyOptionSourceService optionSourceService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/list")
    @Operation(summary = "查询问卷的版本列表")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<List<SurveyVersionRespVO>> getVersionList(@RequestParam("surveyId") Long surveyId) {
        SurveyDO survey = surveyService.getSurvey(surveyId, getLoginUserId());
        List<SurveyVersionDO> versions = versionService.getVersionListBySurveyId(surveyId);
        return success(buildVersionVOList(versions, survey));
    }

    @GetMapping("/get")
    @Operation(summary = "查询问卷版本")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "version", description = "版本号", required = true, example = "2")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyVersionRespVO> getVersion(@RequestParam("surveyId") Long surveyId,
                                                        @RequestParam("version") Integer version) {
        SurveyDO survey = surveyService.getSurvey(surveyId, getLoginUserId());
        SurveyVersionDO versionDO = versionService.getVersion(surveyId, version);
        if (versionDO == null) {
            return success(null);
        }
        SurveyVersionRespVO respVO = buildVersionVOList(Collections.singletonList(versionDO), survey).get(0);
        return success(respVO.setContent(optionSourceService.resolveSchemaOptions(versionDO.getContent())));
    }

    @PutMapping("/restore-draft")
    @Operation(summary = "用历史版本覆盖当前草稿", description = "返回最新的草稿修订号")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "version", description = "版本号", required = true, example = "2"),
            @Parameter(name = "draftRevision", description = "被覆盖的草稿修订号，为空表示不校验", example = "3")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Integer> restoreDraft(@RequestParam("surveyId") Long surveyId,
                                              @RequestParam("version") Integer version,
                                              @RequestParam(value = "draftRevision", required = false) Integer draftRevision) {
        return success(surveyService.restoreDraft(surveyId, version, draftRevision, getLoginUserId()));
    }

    // ========== VO 拼装 ==========

    private List<SurveyVersionRespVO> buildVersionVOList(List<SurveyVersionDO> versions, SurveyDO survey) {
        if (CollUtil.isEmpty(versions)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(versions, version -> NumberUtils.parseLong(version.getCreator())));
        return convertList(versions, version -> {
            SurveyVersionRespVO vo = BeanUtils.toBean(version, SurveyVersionRespVO.class)
                    .setCurrent(ObjUtil.equal(version.getVersion(), survey.getVersion()));
            MapUtils.findAndThen(userMap, NumberUtils.parseLong(version.getCreator()),
                    creator -> vo.setCreatorName(creator.getNickname()));
            return vo;
        });
    }

}
