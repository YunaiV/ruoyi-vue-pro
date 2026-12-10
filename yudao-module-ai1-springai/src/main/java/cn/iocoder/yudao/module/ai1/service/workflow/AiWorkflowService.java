package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphError;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 工作流 Service 接口
 *
 * @author lesan
 */
public interface AiWorkflowService {

    /**
     * 新增 AI 工作流
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createWorkflow(@Valid AiWorkflowSaveReqVO createReqVO);

    /**
     * 更新 AI 工作流
     *
     * @param updateReqVO 更新信息
     */
    void updateWorkflow(@Valid AiWorkflowSaveReqVO updateReqVO);

    /**
     * 删除 AI 工作流
     *
     * @param id 编号
     */
    void deleteWorkflow(Long id);

    /**
     * 校验 AI 工作流存在
     *
     * @param id 编号
     * @return AI 工作流
     */
    AiWorkflowDO validateWorkflowExists(Long id);

    /**
     * 查询 AI 工作流
     *
     * @param id 编号
     * @return AI 工作流
     */
    AiWorkflowDO getWorkflow(Long id);

    /**
     * 按编号查询 AI 工作流列表
     *
     * @param ids 编号数组
     * @return AI 工作流列表
     */
    List<AiWorkflowDO> getWorkflowList(Collection<Long> ids);

    /**
     * 查询指定编号的 AI 工作流 Map
     *
     * @param ids 编号数组
     * @return AI 工作流 Map，key 为编号
     */
    default Map<Long, AiWorkflowDO> getWorkflowMap(Collection<Long> ids) {
        return convertMap(getWorkflowList(ids), AiWorkflowDO::getId);
    }

    /**
     * 查询 AI 工作流分页
     *
     * @param pageReqVO 分页查询
     * @return AI 工作流分页
     */
    PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO);

    /**
     * 完整校验 Vue Flow 工作流图（结构、拓扑、节点配置），不保存
     *
     * @param graph 工作流模型
     * @return 错误列表，通过时为空
     */
    List<AiWorkflowGraphError> validateWorkflowGraph(String graph);

}
