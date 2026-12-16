package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPublishReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowVersionMapper;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphError;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_RESOURCE_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_CODE_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_DISABLED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_GRAPH_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_OWNER;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_PUBLISHED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_PUBLISH_CONFLICT;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_PUBLISH_UNCHANGED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_USED_BY_AGENT;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_VERSION_NOT_EXISTS;

/**
 * AI 工作流 Service 实现类
 *
 * @author lesan
 */
@Service
@Slf4j
public class AiWorkflowServiceImpl implements AiWorkflowService {

    @Resource
    private AiWorkflowMapper workflowMapper;
    @Resource
    private AiWorkflowVersionMapper workflowVersionMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖：Agent 保存时要校验挂载的工作流
    private AiAgentService agentService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖：定时任务保存时要校验工作流可用
    private AiAutomationService automationService;

    // ========== 我的工作流 ==========

    @Override
    public Long createWorkflow(AiWorkflowSaveReqVO createReqVO, Long userId) {
        // 1.1 校验标识唯一
        validateCodeUnique(null, createReqVO.getCode());
        // 1.2 校验图结构：允许保存未完成的图
        validateGraphStructure(createReqVO.getGraph());

        // 2. 插入工作流配置：属于创建用户，默认不公开、没有线上版本
        AiWorkflowDO workflow = BeanUtils.toBean(createReqVO, AiWorkflowDO.class).setId(null)
                .setUserId(userId).setPublicStatus(false);
        workflowMapper.insert(workflow);
        return workflow.getId();
    }

    @Override
    public void updateWorkflow(AiWorkflowSaveReqVO updateReqVO, Long userId) {
        // 1.1 校验存在，并且是自己的
        validateWorkflowOwner(updateReqVO.getId(), userId);
        // 1.2 校验标识唯一
        validateCodeUnique(updateReqVO.getId(), updateReqVO.getCode());
        // 1.3 校验图结构：允许保存未完成的图
        validateGraphStructure(updateReqVO.getGraph());

        // 2. 更新工作流配置：图保存为草稿，线上版本、所属用户、公开状态不随保存变化
        AiWorkflowDO workflow = BeanUtils.toBean(updateReqVO, AiWorkflowDO.class);
        workflowMapper.updateById(workflow);
    }

    @Override
    public void deleteWorkflow(Long id, Long userId) {
        // 1.1 校验存在，并且是自己的
        validateWorkflowOwner(id, userId);
        // 1.2 校验没有被 Agent 挂载
        if (agentService.getAgentCountByWorkflowIds(Collections.singleton(id)) > 0) {
            throw exception(WORKFLOW_USED_BY_AGENT);
        }
        // 1.3 校验没有被定时任务使用
        automationService.validateWorkflowNotUsed(id);

        // 2. 删除工作流配置：版本保留，历史运行按版本号读取运行图
        workflowMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer publishWorkflow(AiWorkflowPublishReqVO publishReqVO, Long userId) {
        // 1.1 校验存在，并且是自己的
        AiWorkflowDO workflow = validateWorkflowOwner(publishReqVO.getId(), userId);
        // 1.2 完整校验草稿：与运行前使用同一校验，不通过时不能发布
        List<AiWorkflowGraphError> errors = validateWorkflowGraph(workflow.getGraph());
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(WORKFLOW_GRAPH_INVALID, errors.get(0).getMessage());
        }
        // 1.3 草稿与线上版本一致时不重复发布
        if (!isWorkflowDraftChanged(workflow)) {
            throw exception(WORKFLOW_PUBLISH_UNCHANGED);
        }

        // 2.1 更新线上版本号：按发布前的版本号条件更新，并发发布时只有一个成功
        Integer version = ObjUtil.defaultIfNull(workflow.getVersion(), 0) + 1;
        if (workflowMapper.updateVersionByIdAndVersion(workflow.getId(), workflow.getVersion(), version) == 0) {
            throw exception(WORKFLOW_PUBLISH_CONFLICT);
        }
        // 2.2 插入版本：保存草稿的快照，之后不再修改
        workflowVersionMapper.insert(new AiWorkflowVersionDO().setWorkflowId(workflow.getId()).setVersion(version)
                .setGraph(workflow.getGraph()).setRemark(publishReqVO.getRemark()));
        return version;
    }

    @Override
    public void updateWorkflowPublicStatus(Long id, Boolean publicStatus, Long userId, boolean manage) {
        // 1.1 校验存在
        AiWorkflowDO workflow = validateWorkflowExists(id);
        boolean owner = userId != null && ObjUtil.equal(workflow.getUserId(), userId);
        if (Boolean.TRUE.equals(publicStatus)) {
            // 1.2 公开：只有所有者可以公开，并且必须已发布（广场上运行、复制的是线上版本）
            if (!owner) {
                throw exception(WORKFLOW_NOT_OWNER);
            }
            if (workflow.getVersion() == null) {
                throw exception(WORKFLOW_NOT_PUBLISHED);
            }
        } else if (!owner && !manage) {
            // 1.3 取消公开：所有者、管理员（强制下架）
            throw exception(WORKFLOW_NOT_OWNER);
        }

        // 2. 更新公开状态
        workflowMapper.updateById(new AiWorkflowDO().setId(id).setPublicStatus(Boolean.TRUE.equals(publicStatus)));
    }

    // ========== 校验 ==========

    @Override
    public AiWorkflowDO validateWorkflowExists(Long id) {
        if (ObjUtil.isNull(id)) {
            throw exception(WORKFLOW_NOT_EXISTS);
        }
        AiWorkflowDO workflow = workflowMapper.selectById(id);
        if (ObjUtil.isNull(workflow)) {
            throw exception(WORKFLOW_NOT_EXISTS);
        }
        return workflow;
    }

    @Override
    public AiWorkflowDO validateWorkflowOwner(Long id, Long userId) {
        AiWorkflowDO workflow = validateWorkflowExists(id);
        if (userId == null || ObjUtil.notEqual(workflow.getUserId(), userId)) {
            throw exception(WORKFLOW_NOT_OWNER);
        }
        return workflow;
    }

    @Override
    public AiWorkflowDO validateWorkflowReadable(Long id, Long userId, boolean manage) {
        AiWorkflowDO workflow = validateWorkflowExists(id);
        if (manage || (userId != null && ObjUtil.equal(workflow.getUserId(), userId))) {
            return workflow;
        }
        // 他人的工作流：已公开、启用并且已发布时可读
        if (AiCommonUtils.isResourcePublic(workflow.getStatus(), workflow.getPublicStatus()) && workflow.getVersion() != null) {
            return workflow;
        }
        throw exception(WORKFLOW_NOT_OWNER);
    }

    @Override
    public AiWorkflowDO validateWorkflowUsable(Long id, Long userId) {
        // 1. 校验存在、启用
        AiWorkflowDO workflow = validateWorkflowExists(id);
        if (CommonStatusEnum.isDisable(workflow.getStatus())) {
            throw exception(WORKFLOW_DISABLED);
        }
        // 2. 校验属于该用户或已公开
        if (!AiCommonUtils.isResourceUsable(workflow.getStatus(), workflow.getPublicStatus(), workflow.getUserId(), userId)) {
            throw exception(WORKFLOW_NOT_OWNER);
        }
        // 3. 校验已发布：正式运行使用线上版本
        if (workflow.getVersion() == null) {
            throw exception(WORKFLOW_NOT_PUBLISHED);
        }
        return workflow;
    }

    @Override
    public void validateWorkflowListUsable(Collection<Long> ids, Long userId) {
        validateWorkflowList(ids, workflow -> AiWorkflowService.isWorkflowUsable(workflow, userId));
    }

    @Override
    public void validateWorkflowListPublic(Collection<Long> ids) {
        validateWorkflowList(ids, workflow -> workflow.getVersion() != null
                && AiCommonUtils.isResourcePublic(workflow.getStatus(), workflow.getPublicStatus()));
    }

    /**
     * 逐个校验工作流存在且满足条件；不满足时抛出资源不可用
     */
    private void validateWorkflowList(Collection<Long> ids, Predicate<AiWorkflowDO> predicate) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<AiWorkflowDO> list = workflowMapper.selectByIds(ids);
        for (Long id : ids) {
            AiWorkflowDO workflow = CollUtil.findOne(list, item -> ObjUtil.equals(item.getId(), id));
            if (workflow == null || !predicate.test(workflow)) {
                throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "工作流", id);
            }
        }
    }

    /**
     * 校验工作流标识唯一；标识为空时不校验
     */
    private void validateCodeUnique(Long id, String code) {
        if (StrUtil.isBlank(code)) {
            return;
        }
        AiWorkflowDO workflow = workflowMapper.selectByCode(code);
        if (ObjUtil.isNull(workflow)) {
            return;
        }
        if (ObjUtil.isNull(id)) {
            throw exception(WORKFLOW_CODE_EXISTS);
        }
        if (ObjUtil.notEqual(workflow.getId(), id)) {
            throw exception(WORKFLOW_CODE_EXISTS);
        }
    }

    /**
     * 保存前校验工作流图：必须是 JSON 对象；空图草稿不校验，允许先保存基本信息；其它只做结构校验（节点、边），允许保存未完成的图。
     * 拓扑与节点配置由 validate 接口与执行前的完整校验负责
     */
    private void validateGraphStructure(String graph) {
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validateStructure(graph);
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(WORKFLOW_GRAPH_INVALID, errors.get(0).getMessage());
        }
    }

    @Override
    public List<AiWorkflowGraphError> validateWorkflowGraph(String graph) {
        // 与运行前使用同一完整校验，支持的节点类型与运行一致
        return AiWorkflowRunGraphValidator.validate(graph).getErrors();
    }

    // ========== 查询 ==========

    @Override
    public AiWorkflowDO getWorkflow(Long id) {
        return workflowMapper.selectById(id);
    }

    @Override
    public List<AiWorkflowDO> getWorkflowList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return workflowMapper.selectByIds(ids);
    }

    @Override
    public List<AiWorkflowDO> getUsableWorkflowList(Long userId) {
        return workflowMapper.selectListByUsable(userId);
    }

    @Override
    public PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO) {
        return workflowMapper.selectPage(pageReqVO);
    }

    @Override
    public boolean isWorkflowDraftChanged(AiWorkflowDO workflow) {
        if (workflow.getVersion() == null) {
            return true;
        }
        AiWorkflowVersionDO version = getWorkflowVersion(workflow.getId(), workflow.getVersion());
        return version == null || ObjUtil.notEqual(version.getGraph(), workflow.getGraph());
    }

    // ========== 版本 ==========

    @Override
    public List<AiWorkflowVersionDO> getWorkflowVersionList(Long workflowId) {
        return workflowVersionMapper.selectListByWorkflowId(workflowId);
    }

    @Override
    public AiWorkflowVersionDO getWorkflowVersion(Long workflowId, Integer version) {
        if (workflowId == null || version == null) {
            return null;
        }
        return workflowVersionMapper.selectByWorkflowIdAndVersion(workflowId, version);
    }

    @Override
    public List<AiWorkflowVersionDO> getWorkflowOnlineVersionList(Collection<AiWorkflowDO> workflows) {
        // 只查已发布的：线上版本号为空表示还没有发布
        Map<Long, Integer> workflowVersions = convertMap(filterList(workflows, workflow -> workflow.getVersion() != null),
                AiWorkflowDO::getId, AiWorkflowDO::getVersion);
        if (workflowVersions.isEmpty()) {
            return Collections.emptyList();
        }
        return workflowVersionMapper.selectListByWorkflowVersions(workflowVersions);
    }

    @Override
    public void restoreWorkflowVersion(Long id, Long userId) {
        // 1. 校验版本存在，并且工作流是自己的
        AiWorkflowVersionDO version = validateWorkflowVersionExists(id);
        validateWorkflowOwner(version.getWorkflowId(), userId);

        // 2. 用版本的图覆盖草稿：线上版本不变，需要重新发布才生效
        workflowMapper.updateById(new AiWorkflowDO().setId(version.getWorkflowId()).setGraph(version.getGraph()));
    }

    /**
     * 校验 AI 工作流版本存在
     *
     * @param id 版本编号
     * @return 版本
     */
    private AiWorkflowVersionDO validateWorkflowVersionExists(Long id) {
        AiWorkflowVersionDO version = id != null ? workflowVersionMapper.selectById(id) : null;
        if (version == null) {
            throw exception(WORKFLOW_VERSION_NOT_EXISTS);
        }
        return version;
    }

}
