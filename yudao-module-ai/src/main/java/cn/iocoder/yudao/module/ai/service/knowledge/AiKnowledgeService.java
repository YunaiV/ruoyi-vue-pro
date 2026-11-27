package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.knowledge.AiKnowledgeUpdateSearchConfigReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import org.springframework.scheduling.annotation.Async;

import java.util.Collection;
import java.util.List;

/**
 * AI 知识库-基础信息 Service 接口
 *
 * @author xiaoxin
 */
public interface AiKnowledgeService {

    /**
     * 创建【我的】知识库
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createKnowledgeMy(AiKnowledgeSaveReqVO createReqVO, Long userId);

    /**
     * 更新【我的】知识库：更换向量模型会重建向量，检索模式切换到含全文时会重建全文索引
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateKnowledgeMy(AiKnowledgeSaveReqVO updateReqVO, Long userId);

    /**
     * 保存召回测试的参数为库配置：searchConfig 与库配置逐字段合并，rerankModelId 为空表示关闭重排
     *
     * @param reqVO  保存请求
     * @param userId 用户编号
     */
    void updateKnowledgeSearchConfigMy(AiKnowledgeUpdateSearchConfigReqVO reqVO, Long userId);

    /**
     * 删除【我的】知识库：被 Agent 使用时不能删除；级联删除文档、分段、向量、全文索引、图片
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteKnowledgeMy(Long id, Long userId);

    /**
     * 重建【我的】知识库的索引（异步）：向量重新写入，并重建全文索引
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void rebuildKnowledgeIndexMy(Long id, Long userId);

    /**
     * 获得知识库
     *
     * @param id 编号
     * @return 知识库
     */
    AiKnowledgeDO getKnowledge(Long id);

    /**
     * 校验知识库是否存在
     *
     * @param id 记录编号
     */
    AiKnowledgeDO validateKnowledgeExists(Long id);

    /**
     * 获得知识库分页
     *
     * @param pageReqVO 分页查询
     * @return 知识库分页
     */
    PageResult<AiKnowledgeDO> getKnowledgePage(AiKnowledgePageReqVO pageReqVO);

    /**
     * 获得知识库列表
     *
     * @param ids 编号集合
     * @return 知识库列表
     */
    List<AiKnowledgeDO> getKnowledgeList(Collection<Long> ids);

    /**
     * 校验知识库可读：管理员可读全部；否则需属于当前用户或已公开
     *
     * @param id      编号
     * @param userId  用户编号
     * @param console 是否为管理员
     * @return 知识库
     */
    AiKnowledgeDO validateKnowledgeReadable(Long id, Long userId, boolean console);

    /**
     * 校验知识库属于当前用户：文档、分段、导入、召回测试等接口使用；公开库的他人和管理员都不可操作
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 知识库
     */
    AiKnowledgeDO validateKnowledgeOwned(Long id, Long userId);

    /**
     * 更新知识库的公开状态（上架、下架市场），仅管理员
     *
     * 上架前提：知识库启用，且至少有一份处理完成的文档
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateKnowledgePublicStatus(Long id, Boolean publicStatus);

    /**
     * 获得指定用户可用的知识库列表：启用，且已公开或属于该用户
     *
     * @param userId 用户编号；为空表示管理后台，只返回已公开的
     * @return 知识库列表
     */
    List<AiKnowledgeDO> getUsableKnowledgeList(Long userId);

    /**
     * 校验知识库均可被指定用户的 Agent 绑定
     *
     * @param ids    编号集合
     * @param userId Agent 创建用户编号
     */
    void validateKnowledgeListUsable(Collection<Long> ids, Long userId);

    /**
     * 校验知识库均已公开且启用，可被公开 Agent 绑定
     *
     * @param ids 编号集合
     */
    void validateKnowledgeListPublic(Collection<Long> ids);

    /**
     * 获得 Agent 当前可用的知识库：Agent 绑定、启用、仍可被 Agent 创建者使用
     *
     * @param agent Agent
     * @return 知识库列表
     */
    List<AiKnowledgeDO> getUsableKnowledgeList(AiAgentDO agent);

    /**
     * 运行时按会话用户复查：返回 ids 中“启用，且属于该用户或已公开”的知识库
     *
     * @param ids    编号集合
     * @param userId 会话用户编号
     * @return 可用的知识库列表
     */
    List<AiKnowledgeDO> getUsableKnowledgeList(Collection<Long> ids, Long userId);

    /**
     * 重建知识库的全文索引（同步）
     *
     * @param id 知识库编号
     */
    void rebuildKnowledgeKeywordIndex(Long id);

    /**
     * 获得引用指定模型的知识库数量：嵌入模型、重排模型、文字识别模型任一命中
     *
     * @param modelId 模型编号
     * @return 知识库数量
     */
    Long getKnowledgeCountByModelId(Long modelId);

    // TODO DONE @AI：如果这里作为入口？我在想，是不是应该 search、index 不要暴露给其它逻辑，而是由于 AiKnowledgeService 统一包装封装，给 controller、其它 service 调用；（先讨论）；已确认不做统一包装：召回直连 AiKnowledgeSearchService，分段预览直连 AiKnowledgeDocumentIndexService，全文索引维护由知识库、分段 Service 内部直接使用 AiKnowledgeKeywordIndexer；整库重建仍以这里为业务入口。
    // TODO @AI：这个是不是放到【同步】后面噢？
    /**
     * 【异步】重建知识库的全文索引
     *
     * @param id 知识库编号
     */
    @Async
    default void rebuildKnowledgeKeywordIndexAsync(Long id) {
        rebuildKnowledgeKeywordIndex(id);
    }

}
