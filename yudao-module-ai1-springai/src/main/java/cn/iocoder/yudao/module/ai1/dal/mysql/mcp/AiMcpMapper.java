package cn.iocoder.yudao.module.ai1.dal.mysql.mcp;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo.AiMcpPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI MCP 服务 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiMcpMapper extends BaseMapperX<AiMcpDO> {

    default PageResult<AiMcpDO> selectPage(AiMcpPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiMcpDO>()
                .likeIfPresent(AiMcpDO::getName, reqVO.getName())
                .eqIfPresent(AiMcpDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiMcpDO::getPublicStatus, reqVO.getPublicStatus())
                .eqIfPresent(AiMcpDO::getUserId, reqVO.getUserId())
                .orderByDesc(AiMcpDO::getId));
    }

    default List<AiMcpDO> selectListByStatusAndOwnerOrPublic(Integer status, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiMcpDO>()
                .eq(AiMcpDO::getStatus, status)
                .and(w -> w.eq(AiMcpDO::getPublicStatus, true).or()
                        .eq(userId != null, AiMcpDO::getUserId, userId))
                .orderByAsc(AiMcpDO::getId));
    }

    default List<AiMcpDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiMcpDO>()
                .eq(AiMcpDO::getStatus, status)
                .orderByAsc(AiMcpDO::getId));
    }

    default void updateForSave(AiMcpDO mcp, boolean clearSnapshotTools) {
        update(mcp, new LambdaUpdateWrapper<AiMcpDO>().eq(AiMcpDO::getId, mcp.getId())
                .set(mcp.getUrl() == null, AiMcpDO::getUrl, null)
                .set(clearSnapshotTools, AiMcpDO::getSnapshotTools, null));
    }

}
