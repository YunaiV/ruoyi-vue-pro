package cn.iocoder.yudao.module.im.dal.mysql.statistics;

import cn.iocoder.yudao.framework.mybatis.core.util.CaseInsensitiveResultMap;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * IM 数据看板 Mapper
 * <p>
 * 独立于业务 Mapper：所有统计 SQL 集中在此，仅服务于 manager 看板，不被其它业务调用，保持各业务 Mapper / Service 不受统计需求污染。
 *
 * @author 芋道源码
 */
@Mapper
public interface ImStatisticsManagerMapper {

    /**
     * 普通聊天消息的条件：类型取 ImContentTypeEnum 里 normal 和 persistent 都为 true 的 9 种用户聊天消息，并排除已撤回的消息
     * <p>
     * RECALL、FRIEND_ADD、群事件等 persistent 为 true 但 normal 为 false 的事件也会落在消息表里，不计入统计
     */
    String NORMAL_MESSAGE_CONDITION = "type IN ("
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@TEXT.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@IMAGE.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@VOICE.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@VIDEO.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@FILE.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@MERGE.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@CARD.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@FACE.type},"
            + "${@cn.iocoder.yudao.module.im.enums.ImContentTypeEnum@MATERIAL.type}"
            + ") AND status <> ${@cn.iocoder.yudao.module.im.enums.message.ImMessageStatusEnum@RECALL.status}";

    /**
     * 启用状态的取值：群未解散、群成员未退出
     */
    String ENABLE_STATUS = "${@cn.iocoder.yudao.framework.common.enums.CommonStatusEnum@ENABLE.status}";

    // ==================== 用户 ====================

    /**
     * 用户总数（system_users）
     */
    @Select("SELECT COUNT(*) FROM system_users WHERE deleted = 0")
    Long selectTotalUserCount();

    /**
     * 区间内新增用户数
     */
    @Select("SELECT COUNT(*) FROM system_users " +
            "WHERE deleted = 0 AND create_time >= #{beginTime} AND create_time < #{endTime}")
    Long selectNewUserCount(@Param("beginTime") LocalDateTime beginTime,
                            @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内活跃用户数：私聊或群聊发过消息的去重用户数
     */
    @Select("SELECT COUNT(DISTINCT user_id) FROM (" +
            "  SELECT sender_id AS user_id FROM im_private_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            "  UNION ALL " +
            "  SELECT sender_id AS user_id FROM im_group_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            ") t")
    Long selectActiveUserCount(@Param("beginTime") LocalDateTime beginTime,
                               @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内每日新增用户数（按天分组）
     *
     * @return [{statDate: "yyyy-MM-dd", count: 123}, ...]
     */
    @Select("SELECT ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('create_time')} AS statDate, COUNT(*) AS count FROM system_users " +
            "WHERE deleted = 0 AND create_time >= #{beginTime} AND create_time < #{endTime} " +
            "GROUP BY ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('create_time')}")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectNewUserDailyCount(@Param("beginTime") LocalDateTime beginTime,
                                                      @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内每日活跃用户数（按天分组、跨私聊+群聊去重）
     */
    @Select("SELECT day AS statDate, COUNT(DISTINCT user_id) AS count FROM (" +
            "  SELECT ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')} AS day, sender_id AS user_id FROM im_private_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            "  UNION ALL " +
            "  SELECT ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')} AS day, sender_id AS user_id FROM im_group_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            ") t GROUP BY day")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectActiveUserDailyCount(@Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime);

    // ==================== 群 ====================

    /**
     * 当前有效群总数
     */
    @Select("SELECT COUNT(*) FROM im_group WHERE deleted = 0 AND status = " + ENABLE_STATUS)
    Long selectTotalGroupCount();

    /**
     * 区间内新建群数
     */
    @Select("SELECT COUNT(*) FROM im_group " +
            "WHERE deleted = 0 AND create_time >= #{beginTime} AND create_time < #{endTime}")
    Long selectNewGroupCount(@Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime);

    /**
     * 群规模分布（按群成员数分桶）
     *
     * @return [{sizeRange: "1-9 人", count: 123}, ...]
     */
    @Select("SELECT sizeRange, COUNT(*) AS count FROM (" +
            "  SELECT " +
            "    CASE " +
            "      WHEN cnt < 10 THEN '1-9 人' " +
            "      WHEN cnt < 50 THEN '10-49 人' " +
            "      WHEN cnt < 200 THEN '50-199 人' " +
            "      ELSE '200+ 人' " +
            "    END AS sizeRange " +
            "  FROM (" +
            "    SELECT g.id, COUNT(m.id) AS cnt " +
            "    FROM im_group g " +
            "    LEFT JOIN im_group_member m ON m.group_id = g.id AND m.status = " + ENABLE_STATUS + " AND m.deleted = 0 " +
            "    WHERE g.deleted = 0 AND g.status = " + ENABLE_STATUS + " " +
            "    GROUP BY g.id" +
            "  ) t0" +
            ") t1 " +
            "GROUP BY sizeRange")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectGroupSizeDistribution();

    // ==================== 消息 ====================

    /**
     * 区间内私聊消息数
     */
    @Select("SELECT COUNT(*) FROM im_private_message " +
            "WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            " AND send_time >= #{beginTime} AND send_time < #{endTime}")
    Long selectPrivateMessageCount(@Param("beginTime") LocalDateTime beginTime,
                                   @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内群聊消息数
     */
    @Select("SELECT COUNT(*) FROM im_group_message " +
            "WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            " AND send_time >= #{beginTime} AND send_time < #{endTime}")
    Long selectGroupMessageCount(@Param("beginTime") LocalDateTime beginTime,
                                 @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内每日私聊消息数（按天分组）
     */
    @Select("SELECT ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')} AS statDate, COUNT(*) AS count FROM im_private_message " +
            "WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            " AND send_time >= #{beginTime} AND send_time < #{endTime} " +
            "GROUP BY ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')}")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectPrivateMessageDailyCount(@Param("beginTime") LocalDateTime beginTime,
                                                             @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内每日群聊消息数（按天分组）
     */
    @Select("SELECT ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')} AS statDate, COUNT(*) AS count FROM im_group_message " +
            "WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            " AND send_time >= #{beginTime} AND send_time < #{endTime} " +
            "GROUP BY ${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@date('send_time')}")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectGroupMessageDailyCount(@Param("beginTime") LocalDateTime beginTime,
                                                           @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内内容类型分布（私聊+群聊合并）
     *
     * @return [{type: 0, count: 123}, ...]
     */
    @Select("SELECT type, COUNT(*) AS count FROM (" +
            "  SELECT type FROM im_private_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            "  UNION ALL " +
            "  SELECT type FROM im_group_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            ") t GROUP BY type")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectMessageTypeDistribution(@Param("beginTime") LocalDateTime beginTime,
                                                            @Param("endTime") LocalDateTime endTime);

    /**
     * 区间内 TOP 发送者（私聊+群聊合并，按消息数倒序）
     *
     * @return [{userId: 1024, messageCount: 1500}, ...]
     */
    @Select("SELECT user_id AS userId, COUNT(*) AS messageCount FROM (" +
            "  SELECT sender_id AS user_id FROM im_private_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            "  UNION ALL " +
            "  SELECT sender_id AS user_id FROM im_group_message " +
            "  WHERE deleted = 0 AND " + NORMAL_MESSAGE_CONDITION +
            "  AND send_time >= #{beginTime} AND send_time < #{endTime}" +
            ") t GROUP BY user_id ORDER BY messageCount DESC " +
            "${@cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils@limitParam('limit', true)}")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectTopSenders(@Param("beginTime") LocalDateTime beginTime,
                                               @Param("endTime") LocalDateTime endTime,
                                               @Param("limit") int limit);

}
