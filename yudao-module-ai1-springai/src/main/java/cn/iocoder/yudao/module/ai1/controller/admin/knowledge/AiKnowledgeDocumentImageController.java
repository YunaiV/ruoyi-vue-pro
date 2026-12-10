package cn.iocoder.yudao.module.ai1.controller.admin.knowledge;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.image.AiKnowledgeDocumentImageRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_DOCUMENT_NOT_EXISTS;

@Tag(name = "管理后台 - AI 知识库文档图片")
@RestController
@RequestMapping("/ai1/knowledge/document-image")
@Validated
public class AiKnowledgeDocumentImageController {

    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;
    @Resource
    private AiKnowledgeDocumentService knowledgeDocumentService;
    @Resource
    private AiKnowledgeService knowledgeService;

    @GetMapping("/list")
    @Operation(summary = "查询指定文档的图片列表", description = "按文档内顺序返回")
    @Parameter(name = "documentId", description = "文档编号", required = true, example = "1024")
    public CommonResult<List<AiKnowledgeDocumentImageRespVO>> getDocumentImageList(
            @RequestParam("documentId") Long documentId) {
        // 1.1 校验文档存在
        AiKnowledgeDocumentDO document = knowledgeDocumentService.getKnowledgeDocument(documentId);
        if (document == null) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        }
        // 1.2 校验知识库属于当前用户：与文档、分段、召回测试一致，公开库的他人和管理员都不可访问图片
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());

        // 2. 查询图片列表
        List<AiKnowledgeDocumentImageDO> images = knowledgeDocumentImageService.getKnowledgeDocumentImageListByDocumentId(documentId);
        return success(BeanUtils.toBean(images, AiKnowledgeDocumentImageRespVO.class));
    }

}
