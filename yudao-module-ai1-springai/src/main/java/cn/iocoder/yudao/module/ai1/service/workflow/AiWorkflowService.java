package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowTestReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import javax.validation.Valid;

/**
 * AI 工作流 Service 接口
 *
 * @author lesan
 */
public interface AiWorkflowService {

    /**
     * 创建 AI 工作流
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
     * 查询 AI 工作流
     *
     * @param id 编号
     * @return AI 工作流
     */
    AiWorkflowDO getWorkflow(Long id);

    /**
<<<<<<< HEAD
     * 获得 AI 工作流分页
=======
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
     * 查询用户可以正式运行的 AI 工作流列表：启用、已发布，且属于该用户或已公开；不含图
     *
     * @param userId 用户编号
     * @return AI 工作流列表
     */
    List<AiWorkflowDO> getUsableWorkflowList(Long userId);

    /**
     * 查询 AI 工作流分页
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
     *
     * @param pageReqVO 分页查询
     * @return AI 工作流分页
     */
    PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO);

    /**
     * 测试 AI 工作流
     *
     * @param testReqVO 测试数据
     */
    Object testWorkflow(AiWorkflowTestReqVO testReqVO);

}
