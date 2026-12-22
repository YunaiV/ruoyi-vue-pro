package cn.iocoder.yudao.module.ai.controller.admin.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeUpdateSearchConfigReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 知识库")
@RestController
@RequestMapping("/ai/knowledge")
@Validated
public class AiKnowledgeController {

    @Resource
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private AdminUserApi adminUserApi;

    // ========== 我的知识库 ==========

    @GetMapping("/my-page")
    @Operation(summary = "查询【我的】知识库分页")
    public CommonResult<PageResult<AiKnowledgeRespVO>> getKnowledgeMyPage(@Validated AiKnowledgePageReqVO pageReqVO) {
        pageReqVO.setUserId(getLoginUserId());
        pageReqVO.setPublicStatus(null);
        return success(buildKnowledgePage(knowledgeService.getKnowledgePage(pageReqVO), false));
    }

    @PostMapping("/create-my")
    @Operation(summary = "新增【我的】知识库")
    public CommonResult<Long> createKnowledgeMy(@RequestBody @Valid AiKnowledgeSaveReqVO createReqVO) {
        return success(knowledgeService.createKnowledgeMy(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-my")
    @Operation(summary = "更新【我的】知识库", description = "公开后本人仍可更新；更换向量模型会重建向量")
    public CommonResult<Boolean> updateKnowledgeMy(@RequestBody @Valid AiKnowledgeSaveReqVO updateReqVO) {
        knowledgeService.updateKnowledgeMy(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/update-search-config")
    @Operation(summary = "更新【我的】知识库检索配置", description = "召回测试的“保存为库配置”；searchConfig 与库配置逐字段合并，rerankModelId 为空表示关闭重排")
    public CommonResult<Boolean> updateKnowledgeSearchConfig(@RequestBody @Valid AiKnowledgeUpdateSearchConfigReqVO reqVO) {
        knowledgeService.updateKnowledgeSearchConfigMy(reqVO, getLoginUserId());
        return success(true);
    }

    @PostMapping("/rebuild-index")
    @Operation(summary = "重建【我的】知识库全文索引", description = "异步：后台按批重建，状态见 searchIndexStatus；失败可重试")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<Boolean> rebuildKnowledgeIndex(@RequestParam("id") Long id) {
        knowledgeService.rebuildKnowledgeIndexMy(id, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】知识库", description = "被 Agent 使用时不能删除")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteKnowledgeMy(@RequestParam("id") Long id) {
        knowledgeService.deleteKnowledgeMy(id, getLoginUserId());
        return success(true);
    }

    // ========== 市场 ==========

    @GetMapping("/market-page")
    @Operation(summary = "查询知识库市场分页", description = "同租户、已公开且启用的知识库；只返回摘要，不含文档、分段")
    public CommonResult<PageResult<AiKnowledgeRespVO>> getKnowledgeMarketPage(@Validated AiKnowledgePageReqVO pageReqVO) {
        PageResult<AiKnowledgeDO> pageResult = knowledgeService.getKnowledgePage(pageReqVO.setUserId(null)
                .setPublicStatus(true).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        List<AiKnowledgeRespVO> list = buildKnowledgeList(pageResult.getList(), true);
        return success(new PageResult<>(convertList(list, knowledge -> new AiKnowledgeRespVO().setId(knowledge.getId())
                .setName(knowledge.getName()).setDescription(knowledge.getDescription()).setAvatar(knowledge.getAvatar())
                .setUserId(knowledge.getUserId()).setOwnerName(knowledge.getOwnerName())
                .setRetrievalMode(knowledge.getRetrievalMode()).setEmbeddingModelName(knowledge.getEmbeddingModelName())
                .setDocumentCount(knowledge.getDocumentCount()).setChunkCount(knowledge.getChunkCount())
                .setAgentCount(knowledge.getAgentCount()).setUpdateTime(knowledge.getUpdateTime())),
                pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询可用知识库精简列表", description = "当前用户可绑定的知识库：启用，且已公开或属于自己")
    public CommonResult<List<AiKnowledgeRespVO>> getKnowledgeSimpleList() {
        List<AiKnowledgeDO> list = knowledgeService.getUsableKnowledgeList(getLoginUserId());
        return success(convertList(list, knowledge -> new AiKnowledgeRespVO().setId(knowledge.getId()).setName(knowledge.getName())
                .setDescription(knowledge.getDescription()).setAvatar(knowledge.getAvatar())
                .setPublicStatus(knowledge.getPublicStatus()).setUserId(knowledge.getUserId())
                .setRetrievalMode(knowledge.getRetrievalMode())));
    }

    @GetMapping("/get")
    @Operation(summary = "查询知识库", description = "本人的知识库、已公开的知识库可读；管理员可读全部")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    public CommonResult<AiKnowledgeRespVO> getKnowledge(@RequestParam("id") Long id) {
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeReadable(id, getLoginUserId(),
                securityFrameworkService.hasPermission("ai:knowledge:query"));
        return success(buildKnowledgeList(Collections.singletonList(knowledge), true).get(0));
    }

    // ========== 控制台 ==========

    @GetMapping("/page")
    @Operation(summary = "查询知识库分页（控制台）", description = "管理员查看租户内全部知识库")
    @PreAuthorize("@ss.hasPermission('ai:knowledge:query')")
    public CommonResult<PageResult<AiKnowledgeRespVO>> getKnowledgePage(@Validated AiKnowledgePageReqVO pageReqVO) {
        return success(buildKnowledgePage(knowledgeService.getKnowledgePage(pageReqVO), true));
    }

    @PutMapping("/update-public-status")
    @Operation(summary = "上架、下架知识库市场", description = "仅管理员；上架前提：知识库启用且至少一份处理完成的文档")
    @Parameter(name = "id", description = "编号", required = true)
    @Parameter(name = "publicStatus", description = "是否公开", required = true)
    @PreAuthorize("@ss.hasPermission('ai:knowledge:update')")
    public CommonResult<Boolean> updateKnowledgePublicStatus(@RequestParam("id") Long id,
                                                             @RequestParam("publicStatus") Boolean publicStatus) {
        knowledgeService.updateKnowledgePublicStatus(id, publicStatus);
        return success(true);
    }

    // ========== 拼接 VO ==========

    private PageResult<AiKnowledgeRespVO> buildKnowledgePage(PageResult<AiKnowledgeDO> pageResult, boolean console) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        return new PageResult<>(buildKnowledgeList(pageResult.getList(), console), pageResult.getTotal());
    }

    /**
     * 拼接完整的 VO：模型展示名按编号从模型表读取，文档数、分段数、引用 Agent、所有者
     */
    private List<AiKnowledgeRespVO> buildKnowledgeList(List<AiKnowledgeDO> list, boolean withOwner) {
        List<Long> ids = convertList(list, AiKnowledgeDO::getId);
        Map<Long, long[]> statsMap = knowledgeDocumentService.getKnowledgeStatsMap(ids);
        Map<Long, AiModelDO> modelMap = modelService.getModelMap(convertSet(list, AiKnowledgeDO::getEmbeddingModelId));
        Map<Long, AdminUserRespDTO> userMap = withOwner ? adminUserApi.getUserMap(convertSet(list, AiKnowledgeDO::getUserId))
                : Collections.emptyMap();
        List<AiAgentDO> agents = agentService.getAgentListByKnowledgeIds(ids);
        return BeanUtils.toBean(list, AiKnowledgeRespVO.class, knowledge -> {
            long[] stats = statsMap.getOrDefault(knowledge.getId(), new long[]{0, 0});
            AiModelDO model = modelMap.get(knowledge.getEmbeddingModelId());
            AdminUserRespDTO owner = userMap.get(knowledge.getUserId());
            List<String> agentNames = convertList(agents, AiAgentDO::getName,
                    agent -> CollUtil.contains(agent.getKnowledgeBaseIds(), knowledge.getId()));
            knowledge.setDocumentCount((int) stats[0]).setChunkCount((int) stats[1])
                    .setEmbeddingModel(model != null ? model.getModel() : null)
                    .setEmbeddingModelName(model != null ? model.getName() : null)
                    .setOwnerName(owner != null ? owner.getNickname() : null)
                    .setAgentNames(agentNames).setAgentCount(agentNames.size());
        });
    }

}
