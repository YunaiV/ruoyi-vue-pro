package cn.iocoder.yudao.module.ai1.dal.mysql.agent;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.agent.vo.AiAgentPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * AI Agent Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiAgentMapper extends BaseMapperX<AiAgentDO> {

    default PageResult<AiAgentDO> selectPage(AiAgentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiAgentDO>()
                .likeIfPresent(AiAgentDO::getName, reqVO.getName())
                .eqIfPresent(AiAgentDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiAgentDO::getCategory, reqVO.getCategory())
                .eqIfPresent(AiAgentDO::getPublicStatus, reqVO.getPublicStatus())
                .eqIfPresent(AiAgentDO::getUserId, reqVO.getUserId())
                .orderByAsc(AiAgentDO::getSort)
                .orderByDesc(AiAgentDO::getId));
    }

    default List<AiAgentDO> selectListByStatusAndOwnerOrPublic(Integer status, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiAgentDO>()
                .eq(AiAgentDO::getStatus, status)
                .and(w -> w.eq(AiAgentDO::getPublicStatus, true).or().eq(AiAgentDO::getUserId, userId))
                .orderByAsc(AiAgentDO::getSort)
                .orderByDesc(AiAgentDO::getId));
    }

    /**
     * 获得 Agent 精简列表：只查询编号、名称、头像；状态为空时不过滤
     */
    // TODO @AI：都加载。然后 controller 里处理哈；
    default List<AiAgentDO> selectSimpleListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiAgentDO>()
                .eqIfPresent(AiAgentDO::getStatus, status)
                .orderByAsc(AiAgentDO::getSort)
                .orderByDesc(AiAgentDO::getId)
                .select(AiAgentDO::getId, AiAgentDO::getName, AiAgentDO::getAvatar));
    }

    default List<AiAgentDO> selectListByStatusAndMemoryEnabled(Integer status, Boolean memoryEnabled) {
        return selectList(new LambdaQueryWrapperX<AiAgentDO>()
                .eq(AiAgentDO::getStatus, status)
                .eq(AiAgentDO::getMemoryEnabled, memoryEnabled)
                .orderByAsc(AiAgentDO::getId));
    }

    default Long selectCountByModelIds(Collection<Long> modelIds) {
        return selectCount(new LambdaQueryWrapperX<AiAgentDO>().in(AiAgentDO::getModelId, modelIds));
    }

    default Long selectCountBySkillIds(Collection<Long> skillIds) {
        return selectCountByListColumn("skill_ids", skillIds);
    }

    default Long selectCountByMcpIds(Collection<Long> mcpIds) {
        return selectCountByListColumn("mcp_ids", mcpIds);
    }

    default Long selectCountByToolIds(Collection<Long> toolIds) {
        return selectCountByListColumn("tool_ids", toolIds);
    }

    default List<AiAgentDO> selectListByToolIds(Collection<Long> toolIds) {
        return selectListByListColumn("tool_ids", toolIds);
    }

    default Long selectCountByWorkflowIds(Collection<Long> workflowIds) {
        return selectCountByListColumn("workflow_ids", workflowIds);
    }

    default Long selectCountByKnowledgeIds(Collection<Long> knowledgeIds) {
        return selectCountByListColumn("knowledge_base_ids", knowledgeIds);
    }

    default List<AiAgentDO> selectListBySkillIds(Collection<Long> skillIds) {
        return selectListByListColumn("skill_ids", skillIds);
    }

    default List<AiAgentDO> selectListByMcpIds(Collection<Long> mcpIds) {
        return selectListByListColumn("mcp_ids", mcpIds);
    }

    default List<AiAgentDO> selectListByKnowledgeIds(Collection<Long> knowledgeIds) {
        return selectListByListColumn("knowledge_base_ids", knowledgeIds);
    }

    default Long selectCountBySandboxConfigId(Long sandboxConfigId) {
        return selectCount(AiAgentDO::getSandboxConfigId, sandboxConfigId);
    }

    default List<AiAgentDO> selectListBySandboxConfigIds(Collection<Long> sandboxConfigIds) {
        return selectList(new LambdaQueryWrapperX<AiAgentDO>().in(AiAgentDO::getSandboxConfigId, sandboxConfigIds));
    }

    default Long selectCountBySensitiveWordConfigId(Long sensitiveWordConfigId) {
        return selectCount(AiAgentDO::getSensitiveWordConfigId, sensitiveWordConfigId);
    }

    default Long selectCountByHookIds(Collection<Long> hookIds) {
        return selectCountByListColumn("hook_ids", hookIds);
    }

    default List<AiAgentDO> selectListByHookIds(Collection<Long> hookIds) {
        return selectListByListColumn("hook_ids", hookIds);
    }

    /**
     * 保存 Agent：沙箱配置编号、敏感词配置编号、指定的工具名称、上下文压缩参数、温度、最大 Token 数显式写入，清空时置空
     */
    default void updateForSave(AiAgentDO agent) {
        update(agent, new LambdaUpdateWrapper<AiAgentDO>().eq(AiAgentDO::getId, agent.getId())
                .set(agent.getSandboxConfigId() == null, AiAgentDO::getSandboxConfigId, null)
                .set(agent.getSensitiveWordConfigId() == null, AiAgentDO::getSensitiveWordConfigId, null)
                .set(agent.getToolChoiceName() == null, AiAgentDO::getToolChoiceName, null)
                .set(agent.getCompactionConfig() == null, AiAgentDO::getCompactionConfig, null)
                .set(agent.getA2aConfig() == null, AiAgentDO::getA2aConfig, null)
                .set(agent.getProviderId() == null, AiAgentDO::getProviderId, null)
                .set(agent.getModelId() == null, AiAgentDO::getModelId, null)
                .set(agent.getTemperature() == null, AiAgentDO::getTemperature, null)
                .set(agent.getMaxTokens() == null, AiAgentDO::getMaxTokens, null));
    }

    default Long selectCountByListColumn(String column, Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return 0L;
        }
        return selectCount(new LambdaQueryWrapperX<AiAgentDO>()
                .apply("(" + MyBatisUtils.findInSet(column, ids) + ")", ids.toArray()));
    }

    default List<AiAgentDO> selectListByListColumn(String column, Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<AiAgentDO>()
                .apply("(" + MyBatisUtils.findInSet(column, ids) + ")", ids.toArray()));
    }

}
