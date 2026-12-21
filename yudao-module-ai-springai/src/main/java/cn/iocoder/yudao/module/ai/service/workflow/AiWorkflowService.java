package cn.iocoder.yudao.module.ai.service.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowPublishReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.version.AiWorkflowVersionRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphError;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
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

    // ========== 我的工作流 ==========

    /**
     * 创建 AI 工作流：属于创建用户，默认不公开、没有线上版本
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createWorkflow(@Valid AiWorkflowSaveReqVO createReqVO, Long userId);

    /**
     * 更新 AI 工作流：只能更新自己的；图保存为草稿，不影响线上版本
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateWorkflow(@Valid AiWorkflowSaveReqVO updateReqVO, Long userId);

    /**
     * 删除 AI 工作流：只能删除自己的；版本保留，供历史运行读取运行图
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteWorkflow(Long id, Long userId);

    /**
     * 发布 AI 工作流：完整校验草稿，通过后保存为新版本并成为线上版本；只能发布自己的
     *
     * @param publishReqVO 发布信息
     * @param userId       用户编号
     * @return 新的版本号
     */
    Integer publishWorkflow(@Valid AiWorkflowPublishReqVO publishReqVO, Long userId);

    /**
     * 公开、取消公开 AI 工作流
     *
     * 所有者可以公开、取消公开自己的工作流；管理员只能取消公开（强制下架）。公开前必须已发布
     *
     * @param id           编号
     * @param publicStatus 是否公开
     * @param userId       用户编号
     * @param manage       是否拥有工作流管理权限
     */
    void updateWorkflowPublicStatus(Long id, Boolean publicStatus, Long userId, boolean manage);

    // ========== 校验 ==========

    /**
     * 校验 AI 工作流存在
     *
     * @param id 编号
     * @return AI 工作流
     */
    AiWorkflowDO validateWorkflowExists(Long id);

    /**
     * 校验 AI 工作流属于指定用户
     *
     * @param id     编号
     * @param userId 用户编号
     * @return AI 工作流
     */
    AiWorkflowDO validateWorkflowOwner(Long id, Long userId);

    /**
     * 校验 AI 工作流可以被指定用户读取：自己的、已公开且启用并发布的；管理员可读全部
     *
     * @param id     编号
     * @param userId 用户编号
     * @param manage 是否拥有工作流管理权限
     * @return AI 工作流
     */
    AiWorkflowDO validateWorkflowReadable(Long id, Long userId, boolean manage);

    /**
     * 校验 AI 工作流可以被指定用户正式运行：启用、已发布，且属于该用户或已公开
     *
     * @param id     编号
     * @param userId 用户编号
     * @return AI 工作流
     */
    AiWorkflowDO validateWorkflowUsable(Long id, Long userId);

    /**
     * 校验 AI 工作流列表都可以被指定用户正式运行：启用、已发布，且属于该用户或已公开；用于 Agent 挂载
     *
     * @param ids    编号集合
     * @param userId 用户编号
     */
    void validateWorkflowListUsable(Collection<Long> ids, Long userId);

    /**
     * 校验 AI 工作流列表都已公开、启用并且已发布；用于已公开 Agent 的挂载
     *
     * @param ids 编号集合
     */
    void validateWorkflowListPublic(Collection<Long> ids);

    /**
     * 判断 AI 工作流能否被指定用户正式运行：启用、已发布，且属于该用户或已公开
     *
     * @param workflow 工作流
     * @param userId   用户编号
     * @return 是否可以正式运行
     */
    static boolean isWorkflowUsable(AiWorkflowDO workflow, Long userId) {
        return workflow != null && workflow.getVersion() != null
                && AiCommonUtils.isResourceUsable(workflow.getStatus(), workflow.getPublicStatus(), workflow.getUserId(), userId);
    }

    // ========== 查询 ==========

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
     * 查询用户可以正式运行的 AI 工作流列表：启用、已发布，且属于该用户或已公开；不含图
     *
     * @param userId 用户编号
     * @return AI 工作流列表
     */
    List<AiWorkflowDO> getUsableWorkflowList(Long userId);

    /**
     * 查询 AI 工作流分页
     *
     * @param pageReqVO 分页查询
     * @return AI 工作流分页
     */
    PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO);

    /**
     * 判断草稿是否有未发布的修改：还没有发布，或者草稿与线上版本的图不一致
     *
     * @param workflow AI 工作流
     * @return 是否有未发布的修改
     */
    boolean isWorkflowDraftChanged(AiWorkflowDO workflow);

    /**
     * 填充工作流图引用的资源名称（models、agents 等），只用于显示
     *
     * 只包含图实际引用、并且查得到的资源，不按资源的状态、归属过滤；没有名称的类别不填充
     *
     * @param workflow 工作流，按它的 graph 填充
     */
    void fillWorkflowResourceNames(AiWorkflowRespVO workflow);

    /**
     * 填充工作流版本的图引用的资源名称：全部版本引用的资源按类别各批量查询一次，再按每个版本自己的图取名称
     *
     * 名称的查询范围与 {@link #fillWorkflowResourceNames(AiWorkflowRespVO)} 一致
     *
     * @param versions 工作流版本列表，按各自的 graph 填充
     */
    void fillWorkflowVersionResourceNames(List<AiWorkflowVersionRespVO> versions);

    /**
     * 完整校验 Vue Flow 工作流图（结构、拓扑、节点配置），不保存
     *
     * @param graph 工作流模型
     * @return 错误列表，通过时为空
     */
    List<AiWorkflowGraphError> validateWorkflowGraph(String graph);

    // ========== 版本 ==========

    /**
     * 获得 AI 工作流的版本列表：按版本号倒序，含发布时的图快照
     *
     * @param workflowId 工作流编号
     * @return 版本列表
     */
    List<AiWorkflowVersionDO> getWorkflowVersionList(Long workflowId);

    /**
     * 获得 AI 工作流的指定版本
     *
     * @param workflowId 工作流编号
     * @param version    版本号
     * @return 版本；不存在时为空
     */
    AiWorkflowVersionDO getWorkflowVersion(Long workflowId, Integer version);

    /**
     * 获得 AI 工作流线上版本列表：按每个工作流当前的线上版本号批量查询，含图快照；还没有发布的工作流跳过
     *
     * @param workflows 工作流列表
     * @return 版本列表
     */
    List<AiWorkflowVersionDO> getWorkflowOnlineVersionList(Collection<AiWorkflowDO> workflows);

    /**
     * 把版本恢复为草稿：用版本的图覆盖草稿，线上版本不变；只能恢复自己的工作流
     *
     * @param id     版本编号
     * @param userId 用户编号
     */
    void restoreWorkflowVersion(Long id, Long userId);

}
