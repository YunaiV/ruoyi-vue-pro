package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateListRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentCreateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentImportPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentProcessRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentUpdateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 知识库文档 Service 接口
 *
 * @author xiaoxin
 */
public interface AiKnowledgeDocumentService {

    // ========== 导入 ==========

    /**
     * 导入预览：按知识库的去重配置，逐个文件返回重复提示，不落库
     *
     * @param reqVO 预览请求
     * @return 预览结果，与请求顺序一致
     */
    List<AiKnowledgeDocumentImportPreviewRespVO> previewKnowledgeDocumentImport(AiKnowledgeDocumentImportPreviewReqVO reqVO);

    /**
     * 新增文档（单个）
     *
     * @param createReqVO 文档创建 Request VO
     * @return 文档编号；被跳过或不导入时为 null
     */
    Long createKnowledgeDocument(AiKnowledgeDocumentCreateReqVO createReqVO);

    /**
     * 新增文档（多个）：提交时重新复查去重；动作为拒绝且有重复时整批不提交
     *
     * @param createListReqVO 批量创建 Request VO
     * @return 逐个文件的处理结果
     */
    AiKnowledgeDocumentCreateListRespVO createKnowledgeDocumentList(AiKnowledgeDocumentCreateListReqVO createListReqVO);

    // ========== 更新、重新处理 ==========

    /**
     * 更新文档的名称与分段规则：不会自动重切，重切请调用 {@link #rechunkKnowledgeDocument(Long)}
     *
     * @param reqVO 更新信息
     */
    void updateKnowledgeDocument(AiKnowledgeDocumentUpdateReqVO reqVO);

    // TODO DONE @AI：rechunk 需要挪到 index 方法里么？上轮讨论已确认暂留在文档 Service：它要先校验并抢占文档的处理状态，再通过代理触发异步处理；
    // 挪到文档索引 Service 后是同一个 Bean 内部调用 @Async 方法，会静默变成同步执行，需要单独设计
    /**
     * 仅重切：沿用已解析的正文，按文档当前分段规则重新分段与向量化；智能分段会重新调用模型
     *
     * @param id 文档编号
     */
    void rechunkKnowledgeDocument(Long id);

    // TODO DONE @AI：rechunk 需要挪到 index 方法里么？同 rechunkKnowledgeDocument，上轮讨论已确认暂留在文档 Service
    /**
     * 重新处理：重新解析 + 重切；失败重试同样走这里
     *
     * @param ids 文档编号
     */
    void reprocessKnowledgeDocumentList(Collection<Long> ids);

    // ========== 删除 ==========

    /**
     * 删除文档
     *
     * @param id 文档编号
     */
    void deleteKnowledgeDocument(Long id);

    /**
     * 批量删除文档
     *
     * @param ids 文档编号
     */
    void deleteKnowledgeDocumentList(Collection<Long> ids);

    /**
     * 根据知识库编号，批量删除文档
     *
     * @param knowledgeId 知识库编号
     */
    void deleteKnowledgeDocumentListByKnowledgeId(Long knowledgeId);

    // ========== 查询 ==========

    /**
     * 查询文档
     *
     * @param id 文档编号
     * @return 文档
     */
    AiKnowledgeDocumentDO getKnowledgeDocument(Long id);

    /**
     * 校验文档是否存在
     *
     * @param id 文档编号
     * @return 文档信息
     */
    AiKnowledgeDocumentDO validateKnowledgeDocumentExists(Long id);

    /**
     * 按编号查询文档列表
     *
     * @param ids 文档编号列表
     * @return 文档列表
     */
    List<AiKnowledgeDocumentDO> getKnowledgeDocumentList(Collection<Long> ids);

    /**
     * 文档的召回次数加 1
     *
     * @param ids 文档编号列表
     */
    void updateKnowledgeDocumentListRetrievalCountIncr(Collection<Long> ids);

    /**
     * 查询指定编号的文档 Map
     *
     * @param ids 文档编号列表
     * @return 文档 Map
     */
    default Map<Long, AiKnowledgeDocumentDO> getKnowledgeDocumentMap(Collection<Long> ids) {
        return convertMap(getKnowledgeDocumentList(ids), AiKnowledgeDocumentDO::getId);
    }

    /**
     * 查询指定知识库的文档列表
     *
     * @param knowledgeId 知识库编号
     * @return 文档列表
     */
    List<AiKnowledgeDocumentDO> getKnowledgeDocumentListByKnowledgeId(Long knowledgeId);

    /**
     * 查询文档分页
     *
     * @param pageReqVO 分页参数
     * @return 文档分页
     */
    PageResult<AiKnowledgeDocumentDO> getKnowledgeDocumentPage(AiKnowledgeDocumentPageReqVO pageReqVO);

    /**
     * 预览文档：原文、Markdown 或解析摘要
     *
     * @param id   文档编号
     * @param type 预览类型：ORIGINAL、MARKDOWN、SUMMARY
     * @return 预览
     */
    AiKnowledgeDocumentPreviewRespVO previewKnowledgeDocument(Long id, String type);

    /**
     * 查询文档处理进度列表
     *
     * @param ids 文档编号
     * @return 处理进度
     */
    List<AiKnowledgeDocumentProcessRespVO> getKnowledgeDocumentProcessList(Collection<Long> ids);

    /**
     * 统计知识库的文档数与分段数（仅处理完成的文档）
     *
     * @param knowledgeIds 知识库编号
     * @return 知识库编号 → [文档数, 分段数]
     */
    Map<Long, long[]> getKnowledgeStatsMap(Collection<Long> knowledgeIds);

    /**
     * 查询知识库下处理完成的文档数量
     *
     * @param knowledgeId 知识库编号
     * @return 文档数
     */
    long getKnowledgeDocumentCountByCompleted(Long knowledgeId);

}
