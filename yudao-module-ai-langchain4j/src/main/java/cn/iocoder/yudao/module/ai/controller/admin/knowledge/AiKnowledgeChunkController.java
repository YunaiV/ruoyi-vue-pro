package cn.iocoder.yudao.module.ai.controller.admin.knowledge;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitEstimateRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import cn.iocoder.yudao.module.ai.service.knowledge.search.AiKnowledgeSearchService;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 知识库分段")
@RestController
@RequestMapping("/ai/knowledge/chunk")
@Validated
public class AiKnowledgeChunkController {

    @Resource
    private AiKnowledgeChunkService knowledgeChunkService;
    @Resource
    private AiKnowledgeIndexService knowledgeIndexService;
    @Resource
    private AiKnowledgeSearchService knowledgeSearchService;
    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiKnowledgeService knowledgeService;

    @GetMapping("/get")
    @Operation(summary = "获取分段详情")
    @Parameter(name = "id", description = "分段编号", required = true, example = "1024")
    public CommonResult<AiKnowledgeChunkRespVO> getKnowledgeChunk(@RequestParam("id") Long id) {
        // 1. 获得分段
        AiKnowledgeChunkDO chunk = knowledgeChunkService.getKnowledgeChunk(id);
        if (chunk == null) {
            return success(null);
        }
        // 2. 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        return success(BeanUtils.toBean(chunk, AiKnowledgeChunkRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获取分段分页", description = "按文档内顺序")
    public CommonResult<PageResult<AiKnowledgeChunkRespVO>> getKnowledgeChunkPage(
            @Validated AiKnowledgeChunkPageReqVO pageReqVO) {
        // 1. 校验文档存在，且所属知识库属于当前用户
        AiKnowledgeDocumentDO document = knowledgeDocumentService.validateKnowledgeDocumentExists(pageReqVO.getDocumentId());
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());
        // 2. 分页查询：限定在该文档内，传了分段编号时精确过滤
        PageResult<AiKnowledgeChunkDO> pageResult = knowledgeChunkService.getKnowledgeChunkPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiKnowledgeChunkRespVO.class));
    }

    @PostMapping("/create")
    @Operation(summary = "创建分段")
    public CommonResult<Long> createKnowledgeChunk(@Valid @RequestBody AiKnowledgeChunkSaveReqVO createReqVO) {
        // 1.1 校验文档存在
        AiKnowledgeDocumentDO document = knowledgeDocumentService.validateKnowledgeDocumentExists(createReqVO.getDocumentId());
        // 1.2 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());
        // 2. 创建分段
        return success(knowledgeChunkService.createKnowledgeChunk(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新分段内容")
    public CommonResult<Boolean> updateKnowledgeChunk(@Valid @RequestBody AiKnowledgeChunkSaveReqVO reqVO) {
        // 1.1 校验分段存在
        AiKnowledgeChunkDO chunk = knowledgeChunkService.validateKnowledgeChunkExists(reqVO.getId());
        // 1.2 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // 2. 更新分段内容
        knowledgeChunkService.updateKnowledgeChunk(reqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启禁用分段")
    public CommonResult<Boolean> updateKnowledgeChunkStatus(@Valid @RequestBody AiKnowledgeChunkUpdateStatusReqVO reqVO) {
        // 1.1 校验分段存在
        AiKnowledgeChunkDO chunk = knowledgeChunkService.validateKnowledgeChunkExists(reqVO.getId());
        // 1.2 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // 2. 更新分段状态
        knowledgeChunkService.updateKnowledgeChunkStatus(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除分段")
    @Parameter(name = "id", description = "分段编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteKnowledgeChunk(@RequestParam("id") Long id) {
        // 1.1 校验分段存在
        AiKnowledgeChunkDO chunk = knowledgeChunkService.validateKnowledgeChunkExists(id);
        // 1.2 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(chunk.getKnowledgeId(), getLoginUserId());
        // 2. 删除分段
        knowledgeChunkService.deleteKnowledgeChunk(id);
        return success(true);
    }

    @PostMapping("/split")
    @Operation(summary = "分段预览", description = "导入第二步：按分段规则解析并切分，不落库")
    public CommonResult<List<AiKnowledgeChunkRespVO>> splitContent(@Valid @RequestBody AiKnowledgeChunkSplitReqVO reqVO) {
        // 1. 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // 2. 解析并切分，不落库
        return success(BeanUtils.toBean(knowledgeIndexService.previewKnowledgeChunkList(reqVO), AiKnowledgeChunkRespVO.class));
    }

    @PostMapping("/split-estimate")
    @Operation(summary = "智能分段调用预估", description = "只解析、不调用模型：返回智能分段预计调用模型的次数，非智能分段为 0")
    public CommonResult<AiKnowledgeChunkSplitEstimateRespVO> estimateSplitCalls(@Valid @RequestBody AiKnowledgeChunkSplitReqVO reqVO) {
        // 1. 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // 2. 只解析、不调用模型，估算智能分段的模型调用次数
        AiKnowledgeChunkSplitEstimateRespVO respVO = new AiKnowledgeChunkSplitEstimateRespVO();
        respVO.setEstimatedModelCalls(knowledgeIndexService.estimateKnowledgeChunkSplitModelCallCount(reqVO));
        return success(respVO);
    }

    @PostMapping("/search")
    @Operation(summary = "召回测试", description = "searchConfig、rerankModelId、retrievalMode 只随本次请求生效，逐字段回落到库配置")
    public CommonResult<AiKnowledgeChunkSearchRespVO> searchKnowledgeChunk(
            @Valid @RequestBody AiKnowledgeChunkSearchReqVO reqVO) {
        // 1. 校验知识库属于当前用户
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        // 2. 召回：本次参数只随本次请求生效，逐字段回落到库配置
        AiKnowledgeChunkSearchRespVO respVO = knowledgeSearchService.searchKnowledgeChunk(new AiKnowledgeChunkSearchReqBO()
                .setKnowledgeId(reqVO.getKnowledgeId()).setContent(reqVO.getContent())
                .setSearchConfig(BeanUtils.toBean(reqVO.getSearchConfig(), AiKnowledgeDO.SearchConfig.class))
                .setRerankModelId(reqVO.getRerankModelId()).setRetrievalMode(reqVO.getRetrievalMode()));
        return success(respVO);
    }

}
