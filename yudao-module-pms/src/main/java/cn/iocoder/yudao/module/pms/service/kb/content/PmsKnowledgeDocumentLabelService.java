package cn.iocoder.yudao.module.pms.service.kb.content;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pms.controller.admin.kb.content.vo.label.PmsKnowledgeDocumentLabelPageReqVO;
import cn.iocoder.yudao.module.pms.controller.admin.kb.content.vo.label.PmsKnowledgeDocumentLabelSaveReqVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeDocumentDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeDocumentLabelDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * PMS 知识库文档标签 Service 接口
 *
 * @author 芋道源码
 */
public interface PmsKnowledgeDocumentLabelService {

    /**
     * 新增文档标签
     *
     * @param saveReqVO 保存信息
     * @return 标签编号
     */
    Long createDocumentLabel(PmsKnowledgeDocumentLabelSaveReqVO saveReqVO);

    /**
     * 更新文档标签
     *
     * @param saveReqVO 保存信息
     */
    void updateDocumentLabel(PmsKnowledgeDocumentLabelSaveReqVO saveReqVO);

    /**
     * 删除文档标签
     *
     * @param id 标签编号
     */
    void deleteDocumentLabel(Long id);

    /**
     * 查询文档标签
     *
     * @param id 标签编号
     * @return 文档标签
     */
    PmsKnowledgeDocumentLabelDO getDocumentLabel(Long id);

    /**
     * 查询文档标签列表
     *
     * @return 标签列表
     */
    List<PmsKnowledgeDocumentLabelDO> getDocumentLabelList();

    /**
     * 按编号查询文档标签列表
     *
     * @param ids 标签编号集合
     * @return 标签列表
     */
    List<PmsKnowledgeDocumentLabelDO> getDocumentLabelList(Collection<Long> ids);

    /**
     * 按编号查询文档标签 Map
     *
     * @param ids 标签编号集合
     * @return 文档标签 Map
     */
    default Map<Long, PmsKnowledgeDocumentLabelDO> getDocumentLabelMap(Collection<Long> ids) {
        return convertMap(getDocumentLabelList(ids), PmsKnowledgeDocumentLabelDO::getId);
    }

    /**
     * 校验文档标签均存在
     *
     * @param ids 标签编号集合
     */
    void validateDocumentLabelList(Collection<Long> ids);

    /**
     * 查询指定标签的文档分页，仅返回当前用户可读的文档
     *
     * @param pageReqVO 分页查询
     * @param userId 用户编号
     * @return 文档分页
     */
    PageResult<PmsKnowledgeDocumentDO> getDocumentPageByLabel(
            PmsKnowledgeDocumentLabelPageReqVO pageReqVO, Long userId);

}
