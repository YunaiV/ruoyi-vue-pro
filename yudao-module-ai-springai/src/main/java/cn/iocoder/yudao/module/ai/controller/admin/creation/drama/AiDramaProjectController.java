package cn.iocoder.yudao.module.ai.controller.admin.creation.drama;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.audio.AiDramaAudioRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.character.AiDramaAppearanceRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.character.AiDramaCharacterRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.location.AiDramaLocationRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.motion.AiDramaMotionReferenceRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.asset.visualAsset.AiDramaVisualAssetRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaComposeReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectDetailRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectMyPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectPublicPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaProjectUpdatePublicReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.project.AiDramaPublicRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.script.AiDramaScriptRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.drama.vo.storyboard.AiDramaStoryboardRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaAudioDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaCharacterAppearanceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaCharacterDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaLocationDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaMotionReferenceDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaProjectDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaScriptDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaStoryboardDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.drama.AiDramaVisualAssetDO;
import cn.iocoder.yudao.module.ai.enums.creation.drama.AiDramaStatusEnum;
import cn.iocoder.yudao.module.ai.service.creation.drama.AiDramaAssetService;
import cn.iocoder.yudao.module.ai.service.creation.drama.AiDramaProjectService;
import cn.iocoder.yudao.module.ai.service.creation.drama.AiDramaScriptService;
import cn.iocoder.yudao.module.ai.service.creation.drama.AiDramaStoryboardService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 短剧项目")
@RestController
@RequestMapping("/ai/drama/project")
@Validated
public class AiDramaProjectController {

    @Resource
    private AiDramaProjectService projectService;
    @Resource
    private AiDramaScriptService scriptService;
    @Resource
    private AiDramaAssetService assetService;
    @Resource
    private AiDramaStoryboardService storyboardService;

    @Resource
    private AdminUserApi adminUserApi;

    // ================ 我的项目 ================

    @PostMapping("/create")
    @Operation(summary = "新增项目")
    public CommonResult<Long> createProject(@Valid @RequestBody AiDramaProjectSaveReqVO createReqVO) {
        return success(projectService.createProject(getLoginUserId(), createReqVO));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】项目")
    public CommonResult<Boolean> updateProjectMy(@Valid @RequestBody AiDramaProjectSaveReqVO updateReqVO) {
        projectService.updateProjectMy(getLoginUserId(), updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】项目")
    @Parameter(name = "id", required = true, description = "项目编号", example = "1024")
    public CommonResult<Boolean> deleteProjectMy(@RequestParam("id") Long id) {
        projectService.deleteProjectMy(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/my-page")
    @Operation(summary = "查询【我的】项目分页")
    public CommonResult<PageResult<AiDramaProjectRespVO>> getProjectMyPage(@Validated AiDramaProjectMyPageReqVO pageReqVO) {
        PageResult<AiDramaProjectDO> pageResult = projectService.getProjectMyPage(getLoginUserId(), pageReqVO);
        List<AiDramaProjectRespVO> list = buildProjectList(pageResult.getList());
        list.forEach(project -> project.setPublicStatus(null)); // 公开状态只由管理员在管理页维护，个人端不返回
        return success(new PageResult<>(list, pageResult.getTotal()));
    }

    @GetMapping("/get-detail-my")
    @Operation(summary = "查询【我的】项目详情", description = "包含剧本、资产、分镜，用于工作台")
    @Parameter(name = "id", required = true, description = "项目编号", example = "1024")
    public CommonResult<AiDramaProjectDetailRespVO> getProjectDetailMy(@RequestParam("id") Long id) {
        AiDramaProjectDO project = projectService.validateProjectMy(id, getLoginUserId());
        AiDramaProjectDetailRespVO detail = buildProjectDetail(project);
        detail.getProject().setPublicStatus(null); // 公开状态只由管理员在管理页维护，个人端不返回
        return success(detail);
    }

    @PostMapping("/compose")
    @Operation(summary = "合成成片", description = "异步合成，前端轮询项目详情的成片状态")
    public CommonResult<Boolean> composeProject(@Valid @RequestBody AiDramaComposeReqVO reqVO) {
        projectService.composeProjectMy(getLoginUserId(), reqVO);
        return success(true);
    }

    // ================ 短剧市场 ================

    @GetMapping("/market-page")
    @Operation(summary = "查询短剧市场分页", description = "同租户已公开、成片已完成的项目")
    public CommonResult<PageResult<AiDramaPublicRespVO>> getProjectMarketPage(@Validated AiDramaProjectPublicPageReqVO pageReqVO) {
        PageResult<AiDramaProjectDO> pageResult = projectService.getProjectPublicPage(pageReqVO);
        return success(new PageResult<>(buildPublicList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/market-detail")
    @Operation(summary = "查询短剧市场详情", description = "只返回成片、梗概、角色等展示信息")
    @Parameter(name = "id", required = true, description = "项目编号", example = "1024")
    public CommonResult<AiDramaPublicRespVO> getProjectMarketDetail(@RequestParam("id") Long id) {
        AiDramaProjectDO project = projectService.getProjectPublic(id);
        AiDramaPublicRespVO respVO = CollUtil.getFirst(buildPublicList(Collections.singletonList(project)));
        // 梗概、角色（取第 1 个形象选用的图，没有时取参考图）
        AiDramaScriptDO script = scriptService.getScriptByProjectId(id);
        respVO.setOutline(script != null ? script.getOutline() : null);
        List<AiDramaCharacterDO> characters = assetService.getCharacterListByProjectId(id);
        Map<Long, List<AiDramaCharacterAppearanceDO>> appearanceMap = assetService.getAppearanceMapByCharacterIds(
                convertList(characters, AiDramaCharacterDO::getId));
        respVO.setCharacters(convertList(characters, character -> {
            AiDramaCharacterAppearanceDO appearance = CollUtil.getFirst(appearanceMap.get(character.getId()));
            String imageUrl = appearance != null ? getSelectedUrl(appearance.getImageUrls(), appearance.getSelectedIndex()) : null;
            return new AiDramaPublicRespVO.Cast().setName(character.getName())
                    .setImageUrl(StrUtil.blankToDefault(imageUrl, character.getReferenceImageUrl()));
        }));
        return success(respVO);
    }

    // ================ 管理 ================

    @GetMapping("/page")
    @Operation(summary = "查询项目分页", description = "用于【短剧制作管理】")
    @PreAuthorize("@ss.hasPermission('ai:drama:query')")
    public CommonResult<PageResult<AiDramaProjectRespVO>> getProjectPage(@Validated AiDramaProjectPageReqVO pageReqVO) {
        PageResult<AiDramaProjectDO> pageResult = projectService.getProjectPage(pageReqVO);
        return success(new PageResult<>(buildProjectList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get-detail")
    @Operation(summary = "查询项目详情", description = "用于【短剧制作管理】只读查看")
    @Parameter(name = "id", required = true, description = "项目编号", example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:drama:query')")
    public CommonResult<AiDramaProjectDetailRespVO> getProjectDetail(@RequestParam("id") Long id) {
        return success(buildProjectDetail(projectService.validateProjectExists(id)));
    }

    @PutMapping("/update-public")
    @Operation(summary = "更新项目的公开状态", description = "用于【短剧制作管理】")
    @PreAuthorize("@ss.hasPermission('ai:drama:update')")
    public CommonResult<Boolean> updateProjectPublicStatus(@Valid @RequestBody AiDramaProjectUpdatePublicReqVO updateReqVO) {
        projectService.updateProjectPublicStatus(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除项目", description = "用于【短剧制作管理】")
    @Parameter(name = "id", required = true, description = "项目编号", example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:drama:delete')")
    public CommonResult<Boolean> deleteProject(@RequestParam("id") Long id) {
        projectService.deleteProject(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<AiDramaProjectRespVO> buildProjectList(List<AiDramaProjectDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiDramaProjectDO::getUserId));
        Map<Long, List<AiDramaStoryboardDO>> storyboardMap = storyboardService.getStoryboardMapByProjectIds(
                convertSet(list, AiDramaProjectDO::getId));
        Map<Long, Long> scriptIdMap = scriptService.getLatestScriptIdMap(convertSet(list, AiDramaProjectDO::getId));
        return BeanUtils.toBean(list, AiDramaProjectRespVO.class, project -> {
            MapUtils.findAndThen(userMap, project.getUserId(), user -> project.setUserNickname(user.getNickname()));
            // 镜头数只统计当前剧本版本的分镜，与详情、合成一致
            Long scriptId = scriptIdMap.get(project.getId());
            List<AiDramaStoryboardDO> storyboards = filterList(storyboardMap.getOrDefault(project.getId(), Collections.emptyList()),
                    storyboard -> ObjUtil.equals(storyboard.getScriptId(), scriptId));
            project.setStoryboardCount(storyboards.size()).setStoryboardSuccessCount((int) count(storyboards,
                    storyboard -> ObjUtil.equals(storyboard.getVideoStatus(), AiDramaStatusEnum.SUCCESS.getStatus())));
        });
    }

    private List<AiDramaPublicRespVO> buildPublicList(List<AiDramaProjectDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Long loginUserId = getLoginUserId();
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiDramaProjectDO::getUserId));
        // 画幅、镜头数使用成片实际的，不使用项目当前的设置
        return convertList(list, project -> BeanUtils.toBean(project, AiDramaPublicRespVO.class, respVO -> {
            respVO.setAspectRatio(project.getComposeAspectRatio()).setStoryboardCount(project.getComposeStoryboardCount())
                    .setOwner(ObjUtil.equals(project.getUserId(), loginUserId));
            MapUtils.findAndThen(userMap, project.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
        }));
    }

    /**
     * 构建项目详情
     *
     * @param project 项目
     */
    private AiDramaProjectDetailRespVO buildProjectDetail(AiDramaProjectDO project) {
        // 1. 角色：带形象、样音
        List<AiDramaCharacterDO> characters = assetService.getCharacterListByProjectId(project.getId());
        Map<Long, List<AiDramaCharacterAppearanceDO>> appearanceMap = assetService.getAppearanceMapByCharacterIds(
                convertList(characters, AiDramaCharacterDO::getId));
        Map<Long, List<AiDramaAudioDO>> audioMap = assetService.getAudioMapByProjectId(project.getId());
        // 1.2 剧本、分镜：分镜只取当前剧本版本的；历史版本的分镜保留，不展示
        AiDramaScriptDO script = scriptService.getScriptByProjectId(project.getId());
        Long scriptId = script != null ? script.getId() : null;
        List<AiDramaStoryboardDO> storyboards = storyboardService.getStoryboardListByProjectId(project.getId());
        // 1.3 成片是否需要重新合成：按项目全部版本的分镜判断（成片可能使用旧版本剧本的镜头）
        String composeStaleReason = projectService.getComposeStaleReason(project, storyboards, scriptId);
        AiDramaProjectRespVO projectVO = CollUtil.getFirst(buildProjectList(Collections.singletonList(project)))
                .setComposeStale(composeStaleReason != null).setComposeStaleReason(composeStaleReason);

        // 2. 拼接
        AiDramaProjectDetailRespVO respVO = new AiDramaProjectDetailRespVO()
                .setProject(projectVO)
                .setScript(BeanUtils.toBean(script, AiDramaScriptRespVO.class))
                .setCharacters(BeanUtils.toBean(characters, AiDramaCharacterRespVO.class, character -> character
                        .setAppearances(BeanUtils.toBean(appearanceMap.getOrDefault(character.getId(), Collections.emptyList()),
                                AiDramaAppearanceRespVO.class))
                        .setAudios(BeanUtils.toBean(audioMap.getOrDefault(character.getId(), Collections.emptyList()),
                                AiDramaAudioRespVO.class))));
        List<AiDramaLocationDO> locations = assetService.getLocationListByProjectId(project.getId());
        respVO.setLocations(BeanUtils.toBean(locations, AiDramaLocationRespVO.class));
        List<AiDramaVisualAssetDO> visualAssets = assetService.getVisualAssetListByProjectId(project.getId());
        respVO.setVisualAssets(BeanUtils.toBean(visualAssets, AiDramaVisualAssetRespVO.class));
        List<AiDramaAudioDO> audios = assetService.getAudioListByProjectId(project.getId());
        respVO.setAudios(BeanUtils.toBean(filterList(audios, audio ->
                audio.getCharacterId() == null), AiDramaAudioRespVO.class));
        List<AiDramaMotionReferenceDO> motionReferences = assetService.getMotionReferenceListByProjectId(project.getId());
        respVO.setMotionReferences(BeanUtils.toBean(motionReferences, AiDramaMotionReferenceRespVO.class));
        return respVO.setStoryboards(BeanUtils.toBean(filterList(storyboards,
                storyboard -> ObjUtil.equals(storyboard.getScriptId(), scriptId)), AiDramaStoryboardRespVO.class));
    }

    private static String getSelectedUrl(List<String> imageUrls, Integer selectedIndex) {
        if (CollUtil.isEmpty(imageUrls) || selectedIndex == null || selectedIndex < 0 || selectedIndex >= imageUrls.size()) {
            return null;
        }
        return imageUrls.get(selectedIndex);
    }

}
