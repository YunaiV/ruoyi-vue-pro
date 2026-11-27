package cn.iocoder.yudao.module.ai.controller.admin.knowledge;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.*;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.bo.AiKnowledgeChunkSearchReqBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 知识库分段")
@RestController
@RequestMapping("/ai/knowledge/chunk")
@Validated
public class AiKnowledgeChunkController {

    @Resource
    private AiKnowledgeChunkService chunkService;
    @Resource
    private AiKnowledgeSearchService searchService;
    @Resource
    private AiKnowledgeDocumentService documentService;
    @Resource
    private AiKnowledgeService knowledgeService;

    @GetMapping("/get")
    @Operation(summary = "获取分段详情")
    @Parameter(name = "id", description = "分段编号", required = true, example = "1024")
    public CommonResult<AiKnowledgeChunkRespVO> getKnowledgeChunk(@RequestParam("id") Long id) {
        // TODO @AI：方法注释；
        AiKnowledgeChunkDO chunk = chunkService.getKnowledgeChunk(id);
        if (chunk == null) {
            return success(null);
        }
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        return success(BeanUtils.toBean(chunk, AiKnowledgeChunkRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获取分段分页", description = "按文档内顺序")
    public CommonResult<PageResult<AiKnowledgeChunkRespVO>> getKnowledgeChunkPage(
            @Valid AiKnowledgeChunkPageReqVO pageReqVO) {
        // TODO @AI：方法注释；
        AiKnowledgeDocumentDO document = documentService.validateKnowledgeDocumentExists(pageReqVO.getDocumentId());
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        PageResult<AiKnowledgeChunkDO> pageResult = chunkService.getKnowledgeChunkPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiKnowledgeChunkRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建分段")
    public CommonResult<Long> createKnowledgeChunk(@Valid @RequestBody AiKnowledgeChunkSaveReqVO createReqVO) {
        // TODO @AI：方法注释；
        AiKnowledgeDocumentDO document = documentService.validateKnowledgeDocumentExists(createReqVO.getDocumentId());
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        return success(chunkService.createKnowledgeChunk(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新分段内容")
    public CommonResult<Boolean> updateKnowledgeChunk(@Valid @RequestBody AiKnowledgeChunkSaveReqVO reqVO) {
        // TODO @AI：方法注释；
        AiKnowledgeChunkDO chunk = chunkService.validateKnowledgeChunkExists(reqVO.getId());
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        chunkService.updateKnowledgeChunk(reqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启禁用分段")
    public CommonResult<Boolean> updateKnowledgeChunkStatus(@Valid @RequestBody AiKnowledgeChunkUpdateStatusReqVO reqVO) {
        // TODO @AI：方法注释；
        AiKnowledgeChunkDO chunk = chunkService.validateKnowledgeChunkExists(reqVO.getId());
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        chunkService.updateKnowledgeChunkStatus(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除分段")
    @Parameter(name = "id", description = "分段编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteKnowledgeChunk(@RequestParam("id") Long id) {
        // TODO @AI：方法注释；
        AiKnowledgeChunkDO chunk = chunkService.validateKnowledgeChunkExists(id);
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        chunkService.deleteKnowledgeChunk(id);
        return success(true);
    }

    @PostMapping("/split")
    @Operation(summary = "分段预览", description = "导入第二步：按分段规则解析并切分，不落库")
    public CommonResult<List<AiKnowledgeChunkRespVO>> splitContent(@Valid @RequestBody AiKnowledgeChunkSplitReqVO reqVO) {
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        return success(BeanUtils.toBean(chunkService.splitContent(reqVO), AiKnowledgeChunkRespVO.class));
    }

    @PostMapping("/split-estimate")
    @Operation(summary = "智能分段调用预估", description = "只解析、不调用模型：返回智能分段预计调用模型的次数，非智能分段为 0")
    public CommonResult<AiKnowledgeChunkSplitEstimateRespVO> estimateSplitCalls(@Valid @RequestBody AiKnowledgeChunkSplitReqVO reqVO) {
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        AiKnowledgeChunkSplitEstimateRespVO respVO = new AiKnowledgeChunkSplitEstimateRespVO();
        // TODO @AI：方法注释；
        respVO.setEstimatedModelCalls(chunkService.estimateSplitModelCalls(reqVO));
        return success(respVO);
    }

    @PostMapping("/search")
    @Operation(summary = "召回测试", description = "searchConfig、rerankModelId、retrievalMode 只随本次请求生效，逐字段回落到库配置")
    public CommonResult<AiKnowledgeChunkSearchRespVO> searchKnowledgeChunk(
            @Valid @RequestBody AiKnowledgeChunkSearchReqVO reqVO) {
        // TODO @AI：方法注释；
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // TODO @AI：方法注释；
        AiKnowledgeChunkSearchRespVO respVO = searchService.searchKnowledgeChunk(new AiKnowledgeChunkSearchReqBO()
                .setKnowledgeId(reqVO.getKnowledgeId()).setContent(reqVO.getContent())
                .setSearchConfig(BeanUtils.toBean(reqVO.getSearchConfig(), AiKnowledgeDO.SearchConfig.class))
                .setRerankModelId(reqVO.getRerankModelId()).setRetrievalMode(reqVO.getRetrievalMode()));
        return success(respVO);
    }

}
