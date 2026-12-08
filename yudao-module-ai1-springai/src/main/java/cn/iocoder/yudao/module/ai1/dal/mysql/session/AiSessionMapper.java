package cn.iocoder.yudao.module.ai1.dal.mysql.session;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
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
                .eqIfPresent(AiSessionDO::getSandboxConfigId, reqVO.getSandboxConfigId())
                .eqIfPresent(AiSessionDO::getSandboxInstanceId, reqVO.getSandboxInstanceId())
                .isNull(reqVO.getSandboxInstanceId() == null, AiSessionDO::getParentSessionId) // 按沙箱实例筛选时，实例可能属于子 Agent 会话，不限制只查用户会话
                .orderByDesc(AiSessionDO::getId));
    }

    default List<AiSessionDO> selectListByUserId(Long userId, Long agentId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eqIfPresent(AiSessionDO::getAgentId, agentId)
                .eq(AiSessionDO::getUserId, userId)
                .isNull(AiSessionDO::getParentSessionId)
                .orderByDesc(AiSessionDO::getPinned)
                .orderByDesc(AiSessionDO::getPinnedTime)
                .orderByDesc(AiSessionDO::getUpdateTime)
                .orderByDesc(AiSessionDO::getId));
    }

    default List<Long> selectUserIdListByAgentId(Long agentId) {
        return convertList(selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .isNull(AiSessionDO::getParentSessionId)
                .select(AiSessionDO::getUserId)
                .groupBy(AiSessionDO::getUserId)
                .orderByAsc(AiSessionDO::getUserId)), AiSessionDO::getUserId);
    }

    default List<AiSessionDO> selectListByAgentIdAndUserId(Long agentId, Long userId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getAgentId, agentId)
                .eq(AiSessionDO::getUserId, userId)
                .isNull(AiSessionDO::getParentSessionId));
    }

    default List<AiSessionDO> selectListByParentSessionIdAndNoticeStatus(Long parentSessionId, Integer noticeStatus) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getParentSessionId, parentSessionId)
                .eq(AiSessionDO::getNoticeStatus, noticeStatus)
                .orderByAsc(AiSessionDO::getId));
    }

    /**
     * 按原通知状态条件更新：并发读取同一条后台结果时，只有一方更新成功
     *
     * @return 更新行数；为 0 表示已被其他执行方读取
     */
    default int updateNoticeStatusByIdAndNoticeStatus(Long id, Integer whereNoticeStatus, Integer noticeStatus) {
        return update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .eq(AiSessionDO::getNoticeStatus, whereNoticeStatus)
                .set(AiSessionDO::getNoticeStatus, noticeStatus)
                .setSql("update_time = update_time"));
    }

    /**
     * 更新标题、置顶：一次更新，实体触发更新时间、更新人的自动填充
     *
     * @param id 编号
     * @param title 标题，为空时不修改
     * @param pinned 是否置顶，为空时不修改
     */
    default void updateTitleAndPinnedById(Long id, String title, Boolean pinned) {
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
    default void updateWebSearchAndReasoningLevelById(Long id, Boolean webSearch, String reasoningLevel) {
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
    default void updateModelIdById(Long id, Long modelId) {
        update(new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id)
                .set(AiSessionDO::getModelId, modelId).set(AiSessionDO::getReasoningLevel, null));
    }

    // ========== 沙箱 ==========

    /**
     * 首次初始化沙箱时写入沙箱配置编号与实例编号：只在会话尚未关联实例时生效，避免覆盖已有关联、留下无人引用的实例
     *
     * @return 更新行数；为 0 表示会话已删除，或已关联实例
     */
    default int updateSandboxByIdAndSandboxInstanceIdIsNull(Long id, Long sandboxConfigId, Long sandboxInstanceId) {
        return update(new AiSessionDO().setSandboxConfigId(sandboxConfigId).setSandboxInstanceId(sandboxInstanceId),
                new LambdaUpdateWrapper<AiSessionDO>().eq(AiSessionDO::getId, id).isNull(AiSessionDO::getSandboxInstanceId));
    }

    /**
     * 查询可复用沙箱实例的会话：同一用户、同一 Agent、同一沙箱配置下，已关联实例的未删除会话，最近的在前
     *
     * 复用是业务查找，不做并发去重：同一时刻首次使用的多个会话可能各自创建实例
     */
    default List<AiSessionDO> selectListByUserIdAndAgentIdAndSandboxConfigId(Long userId, Long agentId, Long sandboxConfigId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getUserId, userId)
                .eq(AiSessionDO::getAgentId, agentId)
                .eq(AiSessionDO::getSandboxConfigId, sandboxConfigId)
                .isNotNull(AiSessionDO::getSandboxInstanceId)
                .orderByDesc(AiSessionDO::getId));
    }

    /**
     * 查询同一用户、同一 Agent 下尚未关联沙箱实例的未删除会话：清理共享实例前，判断是否有会话可能正在复用
     */
    default List<AiSessionDO> selectListByUserIdAndAgentIdAndSandboxInstanceIdIsNull(Long userId, Long agentId) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .eq(AiSessionDO::getUserId, userId)
                .eq(AiSessionDO::getAgentId, agentId)
                .isNull(AiSessionDO::getSandboxInstanceId));
    }

    /**
     * 按沙箱实例查询未删除的会话：沙箱实例列表展示使用
     */
    default List<AiSessionDO> selectListBySandboxInstanceIds(Collection<Long> sandboxInstanceIds) {
        return selectList(new LambdaQueryWrapperX<AiSessionDO>()
                .in(AiSessionDO::getSandboxInstanceId, sandboxInstanceIds)
                .orderByDesc(AiSessionDO::getId));
    }

    /**
     * 按沙箱实例查询会话，包含已逻辑删除、尚未完成目录清理的会话：回收、清理前判断引用该实例的会话是否仍在执行，
     * 以及实例是否仍被其它会话引用。独立实例最多一条，共享实例可能多条
     */
    @Select("<script>SELECT * FROM ai1_session WHERE sandbox_instance_id IN "
            + "<foreach collection='sandboxInstanceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    List<AiSessionDO> selectListBySandboxInstanceIdsIgnoreDeleted(@Param("sandboxInstanceIds") Collection<Long> sandboxInstanceIds);

    /**
     * 查询已逻辑删除、仍关联沙箱实例（待清理）的会话：目录清理的扫描入口，绕过逻辑删除条件
     */
    @Select("SELECT * FROM ai1_session WHERE deleted = 1 AND sandbox_instance_id IS NOT NULL ORDER BY id")
    List<AiSessionDO> selectListByDeletedAndSandboxInstanceIdNotNull();

    /**
     * 目录清理完成后清空已逻辑删除会话的实例关联，绕过逻辑删除条件；会话的活跃时间保持不变
     *
     * @return 更新行数；为 0 表示关联已被清空
     */
    @Update("UPDATE ai1_session SET sandbox_instance_id = NULL WHERE id = #{id} AND sandbox_instance_id = #{sandboxInstanceId}")
    int updateSandboxInstanceIdToNullIgnoreDeleted(@Param("id") Long id, @Param("sandboxInstanceId") Long sandboxInstanceId);

}
