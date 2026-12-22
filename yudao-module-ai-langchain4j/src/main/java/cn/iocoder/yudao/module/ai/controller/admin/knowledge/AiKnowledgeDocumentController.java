package cn.iocoder.yudao.module.ai.controller.admin.knowledge;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentProcessRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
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

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.KNOWLEDGE_DOCUMENT_NOT_EXISTS;

@Tag(name = "管理后台 - AI 知识库文档")
@RestController
@RequestMapping("/ai/knowledge/document")
@Validated
public class AiKnowledgeDocumentController {

    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiKnowledgeService knowledgeService;

    @GetMapping("/page")
    @Operation(summary = "获取文档分页", description = "只允许本人的知识库")
    public CommonResult<PageResult<AiKnowledgeDocumentRespVO>> getKnowledgeDocumentPage(
            @Validated AiKnowledgeDocumentPageReqVO pageReqVO) {
        knowledgeService.validateKnowledgeOwned(pageReqVO.getKnowledgeId(), getLoginUserId());
        PageResult<AiKnowledgeDocumentDO> pageResult = knowledgeDocumentService.getKnowledgeDocumentPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiKnowledgeDocumentRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获取文档详情")
    @Parameter(name = "id", description = "文档编号", required = true, example = "1024")
    public CommonResult<AiKnowledgeDocumentRespVO> getKnowledgeDocument(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(validateDocumentOwned(id), AiKnowledgeDocumentRespVO.class));
    }

    @GetMapping("/get-process-list")
    @Operation(summary = "获取文档处理进度列表", description = "用于轮询处理状态")
    @Parameter(name = "ids", description = "文档编号列表", required = true, example = "1,2,3")
    public CommonResult<List<AiKnowledgeDocumentProcessRespVO>> getKnowledgeDocumentProcessList(
            @RequestParam("ids") List<Long> ids) {
        validateDocumentListOwned(ids);
        return success(knowledgeDocumentService.getKnowledgeDocumentProcessList(ids));
    }

    @GetMapping("/preview")
    @Operation(summary = "预览文档", description = "type：ORIGINAL 原文、MARKDOWN、SUMMARY 解析摘要")
    @Parameter(name = "id", description = "文档编号", required = true, example = "1024")
    @Parameter(name = "type", description = "预览类型", example = "ORIGINAL")
    public CommonResult<AiKnowledgeDocumentPreviewRespVO> previewKnowledgeDocument(
            @RequestParam("id") Long id, @RequestParam(value = "type", required = false) String type) {
        validateDocumentOwned(id);
        return success(knowledgeDocumentService.previewKnowledgeDocument(id, type));
    }

    @PostMapping("/import-preview")
    @Operation(summary = "导入预览", description = "按知识库的去重配置，逐个文件返回重复提示；不落库")
    public CommonResult<List<AiKnowledgeDocumentImportPreviewRespVO>> previewKnowledgeDocumentImport(
            @RequestBody @Valid AiKnowledgeDocumentImportPreviewReqVO reqVO) {
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        return success(knowledgeDocumentService.previewKnowledgeDocumentImport(reqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "新建文档（单个）", description = "被跳过时返回 null")
    public CommonResult<Long> createKnowledgeDocument(@RequestBody @Valid AiKnowledgeDocumentCreateReqVO reqVO) {
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        return success(knowledgeDocumentService.createKnowledgeDocument(reqVO));
    }

    @PostMapping("/create-list")
    @Operation(summary = "新建文档（多个）", description = "提交时重新复查去重；带了导入预览的预期时，与预期不一致的文件不导入并标记 changed；"
            + "没带预期时，动作为拒绝且有重复则整批不提交并报错")
    public CommonResult<AiKnowledgeDocumentCreateListRespVO> createKnowledgeDocumentList(
            @RequestBody @Valid AiKnowledgeDocumentCreateListReqVO reqVO) {
        knowledgeService.validateKnowledgeOwned(reqVO.getKnowledgeId(), getLoginUserId());
        return success(knowledgeDocumentService.createKnowledgeDocumentList(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新文档", description = "修改名称与分段规则；不会自动重切，重切请调用 rechunk")
    public CommonResult<Boolean> updateKnowledgeDocument(@Valid @RequestBody AiKnowledgeDocumentUpdateReqVO reqVO) {
        validateDocumentOwned(reqVO.getId());
        knowledgeDocumentService.updateKnowledgeDocument(reqVO);
        return success(true);
    }

    @PostMapping("/rechunk")
    @Operation(summary = "仅重切", description = "沿用已解析的正文，按文档当前分段规则重新分段；智能分段会重新调用模型")
    @Parameter(name = "id", description = "文档编号", required = true, example = "1024")
    public CommonResult<Boolean> rechunkKnowledgeDocument(@RequestParam("id") Long id) {
        validateDocumentOwned(id);
        knowledgeDocumentService.rechunkKnowledgeDocument(id);
        return success(true);
    }

    @PostMapping("/reprocess")
    @Operation(summary = "重新处理", description = "重新解析 + 重切；处理失败后的重试同样走这里")
    @Parameter(name = "ids", description = "文档编号列表", required = true, example = "1,2,3")
    public CommonResult<Boolean> reprocessKnowledgeDocumentList(@RequestParam("ids") List<Long> ids) {
        validateDocumentListOwned(ids);
        knowledgeDocumentService.reprocessKnowledgeDocumentList(ids);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除文档")
    @Parameter(name = "id", description = "文档编号", required = true, example = "1024")
    public CommonResult<Boolean> deleteKnowledgeDocument(@RequestParam("id") Long id) {
        validateDocumentOwned(id);
        knowledgeDocumentService.deleteKnowledgeDocument(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除文档")
    @Parameter(name = "ids", description = "文档编号列表", required = true, example = "1,2,3")
    public CommonResult<Boolean> deleteKnowledgeDocumentList(@RequestParam("ids") List<Long> ids) {
        validateDocumentListOwned(ids);
        knowledgeDocumentService.deleteKnowledgeDocumentList(ids);
        return success(true);
    }

    // ==================== 权限校验 ====================

    /**
     * 校验文档存在，且所属知识库属于当前用户：公开库的他人和管理员都不可操作文档
     */
    private AiKnowledgeDocumentDO validateDocumentOwned(Long documentId) {
        AiKnowledgeDocumentDO document = knowledgeDocumentService.validateKnowledgeDocumentExists(documentId);
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());
        return document;
    }

    /**
     * 批量校验文档存在，且所属知识库属于当前用户：按入参顺序逐个校验，最先出现的缺失或越权先报错；重复编号按同一文档处理
     */
    private void validateDocumentListOwned(Collection<Long> ids) {
        Map<Long, AiKnowledgeDocumentDO> documentMap = knowledgeDocumentService.getKnowledgeDocumentMap(ids);
        Long userId = getLoginUserId();
        Set<Long> validatedKnowledgeIds = new HashSet<>();
        for (Long id : ids) {
            // 1. 校验文档存在
            AiKnowledgeDocumentDO document = documentMap.get(id);
            if (document == null) {
                throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
            }
            // 2. 校验所属知识库属于当前用户：同一知识库只校验一次
            if (validatedKnowledgeIds.add(document.getKnowledgeId())) {
                knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), userId);
            }
        }
    }

}
