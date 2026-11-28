package cn.iocoder.yudao.module.ai.dal.mysql.requestlog;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * AI 用量分析的消息侧 Mapper：只统计真实消息数（用户与助手消息合计）及最后消息时间，排除已删除的会话与消息
 *
 * 活跃用户、会话数等可从请求日志准确统计的指标，统一由 {@link AiRequestLogMapper} 聚合；
 * 模型多轮请求与消息不是一一对应，因此消息数仍从消息表统计
 *
 * 分组表达式由调用方按固定维度生成，经 ${} 拼接；筛选条件均使用 #{} 绑定
 *
 * @author 芋道源码
 */
@Mapper
public interface AiUsageSessionMapper {

    // TODO @AI：mybatis plus join 简化可以么？

    String FROM_WHERE = "FROM ai_session_message m " +
            "INNER JOIN ai_session s ON m.session_id = s.id AND s.deleted = 0 " +
            "WHERE m.deleted = 0 " +
            "<if test='beginTime != null'> AND m.create_time &gt;= #{beginTime}</if> " +
            "<if test='endTime != null'> AND m.create_time &lt;= #{endTime}</if> " +
            "<if test='agentId != null'> AND s.agent_id = #{agentId}</if> " +
            "<if test='userId != null'> AND s.user_id = #{userId}</if> " +
            "<if test='modelId != null'> AND m.model_id = #{modelId}</if> ";

    // TODO @AI：mybatis plus join 简化可以么？

    /**
     * 消息数汇总：用户与助手消息合计
     */
    @Select("<script>SELECT COUNT(*) " + FROM_WHERE + "</script>")
    Long selectMessageCount(@Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime,
                            @Param("agentId") Long agentId, @Param("userId") Long userId,
                            @Param("modelId") Long modelId);

    // TODO @AI：mybatis plus join 简化可以么？

    /**
     * 消息数趋势：按日期分组，hourExpr 非空时再按小时分组；只返回有消息的时间点
     *
     * @param dateExpr 日期表达式，例如 CAST(m.create_time AS DATE)
     * @param hourExpr 小时表达式，按日时为空
     */
    @Select("<script>SELECT ${dateExpr} AS stat_date, " +
            "<if test='hourExpr != null'>${hourExpr}</if><if test='hourExpr == null'>0</if> AS stat_hour, " +
            "COUNT(*) AS message_count " + FROM_WHERE +
            "GROUP BY ${dateExpr}<if test='hourExpr != null'>, ${hourExpr}</if></script>")
    List<Map<String, Object>> selectTrendList(@Param("dateExpr") String dateExpr, @Param("hourExpr") String hourExpr,
                                              @Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime,
                                              @Param("agentId") Long agentId, @Param("userId") Long userId,
                                              @Param("modelId") Long modelId);

    // TODO @AI：mybatis plus join 简化可以么？

    /**
     * 消息数明细：按维度分组，返回消息数与最后消息时间
     *
     * @param keyExpr 分组表达式，例如 s.user_id、s.agent_id、m.model_id、CAST(m.create_time AS DATE)
     */
    @Select("<script>SELECT ${keyExpr} AS group_key, COUNT(*) AS message_count, MAX(m.create_time) AS last_time " +
            FROM_WHERE + "AND ${keyExpr} IS NOT NULL GROUP BY ${keyExpr}</script>")
    List<Map<String, Object>> selectGroupList(@Param("keyExpr") String keyExpr,
                                              @Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime,
                                              @Param("agentId") Long agentId, @Param("userId") Long userId,
                                              @Param("modelId") Long modelId);

}
