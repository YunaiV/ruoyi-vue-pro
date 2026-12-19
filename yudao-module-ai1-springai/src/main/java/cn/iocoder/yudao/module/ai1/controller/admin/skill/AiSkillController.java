package cn.iocoder.yudao.module.ai1.controller.admin.skill;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftOptimizeReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.enums.AiPermissionConstants;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.annotation.Resource;
import javax.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static java.util.Collections.singletonList;

@Tag(name = "管理后台 - AI 技能")
@RestController
@RequestMapping("/ai1/skill")
@Validated
public class AiSkillController {

    @Resource
    private AiSkillService skillService;
    @Resource
    private AiSkillFileService skillFileService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    // ========== 个人 ==========

    @GetMapping("/my-page")
<<<<<<< HEAD
    @Operation(summary = "获得【我的】技能分页")
    public CommonResult<PageResult<AiSkillRespVO>> getSkillMyPage(@Valid AiSkillPageReqVO pageReqVO) {
        pageReqVO.setUserId(getLoginUserId());
        return success(buildSkillPage(skillService.getSkillPage(pageReqVO)));
=======
    @Operation(summary = "查询【我的】技能分页", description = "引用的 Agent 只包含当前用户可见的")
    public CommonResult<PageResult<AiSkillRespVO>> getSkillMyPage(@Validated AiSkillPageReqVO pageReqVO) {
        Long userId = getLoginUserId();
        return success(buildSkillPage(skillService.getSkillPage(pageReqVO.setUserId(userId)), userId));
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    }

    @PostMapping("/create-my")
    @Operation(summary = "新增【我的】技能", description = "自动生成固定文件 SKILL.md、scripts/、reference/；默认私有")
    @PreAuthorize("@ss.hasPermission('ai1:skill:create')")
    public CommonResult<Long> createSkillMy(@Valid @RequestBody AiSkillSaveReqVO createReqVO) {
        return success(skillService.createSkillMy(createReqVO, getLoginUserId()));
    }

    @PostMapping("/import-my")
    @Operation(summary = "ZIP 导入【我的】技能", description = "单个 ZIP 对应一个技能，根级必须有 SKILL.md；默认私有")
    @PreAuthorize("@ss.hasPermission('ai1:skill:create')")
    public CommonResult<Long> importSkillMy(@RequestParam("file") MultipartFile file) throws IOException {
        return success(skillService.importSkillMy(file.getBytes(), getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】技能", description = "名称不可修改；公开后本人仍可更新")
    @PreAuthorize("@ss.hasPermission('ai1:skill:update')")
    public CommonResult<Boolean> updateSkillMy(@Valid @RequestBody AiSkillSaveReqVO updateReqVO) {
        skillService.updateSkillMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】技能", description = "被 Agent 使用时不能删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:skill:delete')")
    public CommonResult<Boolean> deleteSkillMy(@RequestParam("id") Long id) {
        skillService.deleteSkillMy(id, getLoginUserId());
        return success(true);
    }

    @PostMapping("/generate-draft")
    @Operation(summary = "AI 生成 SKILL.md 草稿", description = "按需求说明生成整篇，不参考当前内容；只返回草稿文本，不落库，确认后由前端回填编辑器，再由用户保存")
    @PreAuthorize("@ss.hasPermission('ai1:skill:update')")
    public CommonResult<String> generateSkillDraft(@Valid @RequestBody AiSkillDraftReqVO reqVO) {
        return success(skillService.generateSkillDraft(getLoginUserId(), reqVO));
    }

    @PostMapping("/optimize-draft")
    @Operation(summary = "AI 优化 / 改写 SKILL.md 草稿", description = "基于编辑器中的当前内容优化或改写；只返回草稿文本，不落库，确认后由前端回填编辑器，再由用户保存")
    @PreAuthorize("@ss.hasPermission('ai1:skill:update')")
    public CommonResult<String> optimizeSkillDraft(@Valid @RequestBody AiSkillDraftOptimizeReqVO reqVO) {
        return success(skillService.optimizeSkillDraft(getLoginUserId(), reqVO));
    }

    // ========== 市场 ==========

    @GetMapping("/market-page")
<<<<<<< HEAD
    @Operation(summary = "获得技能市场分页", description = "只包含本租户已公开且启用的技能")
    public CommonResult<PageResult<AiSkillRespVO>> getSkillMarketPage(@Valid AiSkillPageReqVO pageReqVO) {
=======
    @Operation(summary = "查询技能市场分页", description = "只包含本租户已公开且启用的技能；引用的 Agent 只包含当前用户可见的")
    public CommonResult<PageResult<AiSkillRespVO>> getSkillMarketPage(@Validated AiSkillPageReqVO pageReqVO) {
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        return success(buildSkillPage(skillService.getSkillPage(pageReqVO.setUserId(null).setPublicStatus(true)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()))));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询可用技能精简列表", description = "当前用户可绑定的技能：启用，且已公开或属于自己；不返回文件内容")
    public CommonResult<List<AiSkillRespVO>> getSkillSimpleList() {
        List<AiSkillDO> list = skillService.getUsableSkillList(getLoginUserId());
        return success(convertList(list, skill -> new AiSkillRespVO().setId(skill.getId()).setName(skill.getName())
                .setDescription(skill.getDescription()).setPublicStatus(skill.getPublicStatus()).setUserId(skill.getUserId())));
    }

    @GetMapping("/get")
<<<<<<< HEAD
    @Operation(summary = "获得技能", description = "本人的技能、同租户已公开且启用的技能可读；拥有发布权限的管理员可读全部")
=======
    @Operation(summary = "查询技能", description = "本人的技能、同租户已公开且启用的技能可读；拥有发布权限的管理员可读全部；"
            + "引用的 Agent 只包含当前用户可见的")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiSkillRespVO> getSkill(@RequestParam("id") Long id) {
        boolean publishPermission = securityFrameworkService.hasPermission(AiPermissionConstants.SKILL_PUBLISH);
        AiSkillDO skill = skillService.validateSkillReadable(id, getLoginUserId(), publishPermission);
        return success(buildSkillList(singletonList(skill)).get(0));
    }

    // ========== 控制台：只保留查询与公开、下架 ==========

    @GetMapping("/page")
    @Operation(summary = "查询技能分页（控制台）")
    @PreAuthorize("@ss.hasPermission('ai1:skill:query')")
    public CommonResult<PageResult<AiSkillRespVO>> getSkillPage(@Valid AiSkillPageReqVO pageReqVO) {
        return success(buildSkillPage(skillService.getSkillPage(pageReqVO)));
    }

    @PutMapping("/update-public-status")
    @Operation(summary = "上架、下架技能市场", description = "允许与已公开的技能重名；下架保留 Agent 引用")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai1:skill:publish')")
    public CommonResult<Boolean> updateSkillPublicStatus(@RequestParam("id") Long id,
                                                         @RequestParam("publicStatus") Boolean publicStatus) {
        skillService.updateSkillPublicStatus(id, publicStatus);
        return success(true);
    }

    // ========== 拼接 VO ==========

    private PageResult<AiSkillRespVO> buildSkillPage(PageResult<AiSkillDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        return new PageResult<>(buildSkillList(pageResult.getList()), pageResult.getTotal());
    }

    /**
     * 拼接关联数据：文件数量、引用的 Agent
     */
    private List<AiSkillRespVO> buildSkillList(List<AiSkillDO> list) {
        List<Long> skillIds = convertList(list, AiSkillDO::getId);
        Map<Long, Integer> fileCountMap = skillFileService.getSkillFileCountMap(skillIds);
        List<AiAgentDO> agents = agentService.getAgentListBySkillIds(skillIds);
        return BeanUtils.toBean(list, AiSkillRespVO.class, skill -> skill
                .setFileCount(fileCountMap.getOrDefault(skill.getId(), 0))
                .setAgentNames(convertList(agents, AiAgentDO::getName, agent -> CollUtil.contains(agent.getSkillIds(), skill.getId()))));
    }

}
