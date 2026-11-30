package cn.iocoder.yudao.module.ai1.dal.mysql.session;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * AI 会话 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSessionMapper extends BaseMapperX<AiSessionDO> {

    default PageResult<AiSessionDO> selectPage(AiSessionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSessionDO>()
                .eqIfPresent(AiSessionDO::getAgentId, reqVO.getAgentId())
                .likeIfPresent(AiSessionDO::getTitle, reqVO.getTitle())
                .eqIfPresent(AiSessionDO::getUserId, reqVO.getUserId())
                .betweenIfPresent(AiSessionDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AiSessionDO::getId));
    }

    default List<AiSessionDO> selectListByUserId(Long userId, Long agentId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getUserId, userId)
                .eqIfPresent(AiSessionDO::getAgentId, agentId)
                .orderByDesc(AiSessionDO::getPinned)
                .orderByDesc(AiSessionDO::getPinnedTime)
                .orderByDesc(AiSessionDO::getUpdateTime)
                .orderByDesc(AiSessionDO::getId));
    }

    default List<Long> selectUserIdListByAgentId(Long agentId) {
        return convertList(selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .select(AiSessionDO::getUserId)
                .groupBy(AiSessionDO::getUserId)
                .orderByAsc(AiSessionDO::getUserId)), AiSessionDO::getUserId);
    }

    default List<AiSessionDO> selectListByAgentIdAndUserId(Long agentId, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .eq(AiSessionDO::getUserId, userId));
    }

    /**
     * 更新标题、置顶：一次更新，实体触发更新时间、更新人的自动填充
     *
     * @param id 编号
     * @param title 标题，为空时不修改
     * @param pinned 是否置顶，为空时不修改
     */
    default void updateTitleAndPinned(Long id, String title, Boolean pinned) {
        LambdaUpdateWrapper<AiSessionDO> wrapper = new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id);
        // 置顶时间显式写入，取消置顶时清空
        if (pinned != null) {
            wrapper.set(AiSessionDO::getPinnedTime, pinned ? LocalDateTime.now() : null);
        }
        update(new AiSessionDO().setTitle(title).setPinned(pinned), wrapper);
    }

    /**
     * 更新联网搜索、思考档位：只改字段，会话的活跃时间保持不变
     *
     * @param id 编号
     * @param webSearch 是否联网搜索，为空时不修改
     * @param reasoningLevel 思考档位，为 null 时不修改，空串时清空（使用模型默认档位）
     */
    default void updateSettings(Long id, Boolean webSearch, String reasoningLevel) {
        LambdaUpdateWrapper<AiSessionDO> wrapper = new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .setSql("update_time = update_time");
        if (webSearch != null) {
            wrapper.set(AiSessionDO::getWebSearch, webSearch);
        }
        if (reasoningLevel != null) {
            wrapper.set(AiSessionDO::getReasoningLevel, StrUtil.emptyToNull(reasoningLevel));
        }
        update(wrapper);
    }

    /**
     * 取得会话行锁，持有到事务提交；不改任何字段，会话的活跃时间保持不变
     *
     * 使用更新语句而不是 FOR UPDATE：各数据库通用，并与发送消息时刷新活跃时间取的是同一把行锁
     *
     * @param id 编号
     * @return 匹配行数；为 0 表示会话不存在或已删除。MySQL 驱动需保持默认的 useAffectedRows=false
     */
    default int updateForLockById(Long id) {
        return update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .setSql("update_time = update_time"));
    }

    /**
     * 切换会话模型：显式写入，支持置空；思考档位按模型区分，同时恢复为模型默认档位
     */
    default void updateModelId(Long id, Long modelId) {
        update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .set(AiSessionDO::getModelId, modelId).set(AiSessionDO::getReasoningLevel, null));
    }

}
