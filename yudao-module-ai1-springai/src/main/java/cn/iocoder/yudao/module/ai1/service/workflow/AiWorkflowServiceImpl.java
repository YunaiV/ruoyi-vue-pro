package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.AiWorkflowSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphError;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_CODE_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_GRAPH_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NOT_EXISTS;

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

    @Override
    public Long createWorkflow(AiWorkflowSaveReqVO createReqVO) {
        // 1.1 校验标识唯一
        validateCodeUnique(null, createReqVO.getCode());
        // 1.2 校验图结构：允许保存未完成的图
        validateGraphStructure(createReqVO.getGraph());

        // 2. 插入工作流配置
        AiWorkflowDO workflow = BeanUtils.toBean(createReqVO, AiWorkflowDO.class);
        workflowMapper.insert(workflow);
        return workflow.getId();
    }

    @Override
    public void updateWorkflow(AiWorkflowSaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateWorkflowExists(updateReqVO.getId());
        // 1.2 校验标识唯一
        validateCodeUnique(updateReqVO.getId(), updateReqVO.getCode());
        // 1.3 校验图结构：允许保存未完成的图
        validateGraphStructure(updateReqVO.getGraph());

        // 2. 更新工作流配置
        AiWorkflowDO workflow = BeanUtils.toBean(updateReqVO, AiWorkflowDO.class);
        workflowMapper.updateById(workflow);
    }

    @Override
    public void deleteWorkflow(Long id) {
        // 1. 校验存在
        validateWorkflowExists(id);

        // 2. 删除工作流配置
        workflowMapper.deleteById(id);
    }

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
    public PageResult<AiWorkflowDO> getWorkflowPage(AiWorkflowPageReqVO pageReqVO) {
        return workflowMapper.selectPage(pageReqVO);
    }

}
