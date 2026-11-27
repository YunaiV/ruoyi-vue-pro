package cn.iocoder.yudao.module.ai.controller.admin.knowledge;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.image.AiKnowledgeDocumentImageRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.image.AiKnowledgeDocumentImageService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.KNOWLEDGE_DOCUMENT_NOT_EXISTS;

@Tag(name = "管理后台 - AI 知识库文档图片")
@RestController
@RequestMapping("/ai/knowledge/document-image")
@Validated
public class AiKnowledgeDocumentImageController {

    @Resource
    private AiKnowledgeDocumentImageService imageService;
    @Resource
    private AiKnowledgeDocumentService documentService;
    @Resource
    private AiKnowledgeService knowledgeService;

    @GetMapping("/list")
    @Operation(summary = "获得文档的图片列表", description = "按文档内顺序返回；公开存储返回文件地址，私有存储返回临时签名地址")
    @Parameter(name = "documentId", description = "文档编号", required = true, example = "1024")
    public CommonResult<List<AiKnowledgeDocumentImageRespVO>> getDocumentImageList(
            @RequestParam("documentId") Long documentId) {
        // 1.1 校验文档存在
        AiKnowledgeDocumentDO document = documentService.getKnowledgeDocument(documentId);
        if (document == null) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        }
        // 1.2 校验知识库属于当前用户：与文档、分段、召回测试一致，公开库的他人和管理员都不可访问图片
        knowledgeService.validateKnowledgeOwned(document.getKnowledgeId(), getLoginUserId());

        // 2. 查询图片，转换访问地址
        // TODO @AI：不用 imageService.getAccessUrl(image)) 把？有点过度了。。。
        //  （保留：图片归档在项目文件服务，S3 关闭公开访问时，持久化的文件地址不能直接打开，需要签名；
        //  公开存储、外链图片由 getAccessUrl 原样返回。召回测试的图片也走同一方法）
        // TODO @AI：看看，可能暂时不用；对齐项目 的风格噢；
        // TODO @AI：外链图片，都上传到我们自己，然后再处理；保持统一；
        List<AiKnowledgeDocumentImageDO> images = imageService.getImageListByDocumentId(documentId);
        return success(convertList(images, image -> BeanUtils.toBean(image, AiKnowledgeDocumentImageRespVO.class)
                .setUrl(imageService.getAccessUrl(image))));
    }

}
