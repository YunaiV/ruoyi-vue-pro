package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

/**
 * AI 工作流版本 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiWorkflowVersionMapper extends BaseMapperX<AiWorkflowVersionDO> {

    default AiWorkflowVersionDO selectByWorkflowIdAndVersion(Long workflowId, Integer version) {
        return selectOne(AiWorkflowVersionDO::getWorkflowId, workflowId, AiWorkflowVersionDO::getVersion, version);
    }

    /**
     * 按（工作流编号，版本号）批量查询版本：一次查询，条件为 (workflow_id = ? AND version = ?) OR ...
     *
     * @param workflowVersions 工作流编号到版本号的映射，调用方保证非空
     * @return 版本列表
     */
    default List<AiWorkflowVersionDO> selectListByWorkflowVersions(Map<Long, Integer> workflowVersions) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowVersionDO>().and(w -> workflowVersions.forEach(
                (workflowId, version) -> w.or(o -> o.eq(AiWorkflowVersionDO::getWorkflowId, workflowId)
                        .eq(AiWorkflowVersionDO::getVersion, version)))));
    }

    default List<AiWorkflowVersionDO> selectListByWorkflowId(Long workflowId) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowVersionDO>()
                .eq(AiWorkflowVersionDO::getWorkflowId, workflowId)
                .orderByDesc(AiWorkflowVersionDO::getVersion));
    }

}
