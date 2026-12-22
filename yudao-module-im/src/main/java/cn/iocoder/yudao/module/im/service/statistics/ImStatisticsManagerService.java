package cn.iocoder.yudao.module.im.service.statistics;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * IM 数据看板 Service 接口
 * <p>
 * 仅服务于 manager 后台统计页，独立于业务 Service，避免污染。
 * 返回的均为聚合后的简单结构，由 Controller 负责 VO 装配与昵称回填。
 *
 * @author 芋道源码
 */
public interface ImStatisticsManagerService {

    // ==================== 用户 ====================

    /**
     * 查询用户总数
     *
     * @return 用户总数
     */
    Long getTotalUserCount();

    /**
     * 查询区间内新增用户数
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 新增用户数
     */
    Long getNewUserCount(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内活跃用户数（私聊 + 群聊去重）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 活跃用户数
     */
    Long getActiveUserCount(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内每日新增用户数 Map（key 为当天零点）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 每日新增用户数 Map
     */
    Map<LocalDateTime, Long> getNewUserDailyCountMap(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内每日活跃用户数 Map（key 为当天零点）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 每日活跃用户数 Map
     */
    Map<LocalDateTime, Long> getActiveUserDailyCountMap(LocalDateTime beginTime, LocalDateTime endTime);

    // ==================== 群 ====================

    /**
     * 查询群总数
     *
     * @return 群总数
     */
    Long getTotalGroupCount();

    /**
     * 查询区间内新建群数
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 新建群数
     */
    Long getNewGroupCount(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询群规模分布 Map（key 为分桶名）
     *
     * @return 群规模分布 Map
     */
    Map<String, Long> getGroupSizeCountMap();

    // ==================== 消息 ====================

    /**
     * 查询区间内私聊消息数
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 私聊消息数
     */
    Long getPrivateMessageCount(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内群聊消息数
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 群聊消息数
     */
    Long getGroupMessageCount(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内每日私聊消息数 Map（key 为当天零点）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 每日私聊消息数 Map
     */
    Map<LocalDateTime, Long> getPrivateMessageDailyCountMap(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内每日群聊消息数 Map（key 为当天零点）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 每日群聊消息数 Map
     */
    Map<LocalDateTime, Long> getGroupMessageDailyCountMap(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内内容类型分布 Map（key 为消息类型）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @return 内容类型分布 Map
     */
    Map<Integer, Long> getMessageTypeCountMap(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询区间内 TOP 发送者 Map（key 为用户编号，value 为消息数）
     *
     * @param beginTime 开始时间
     * @param endTime 结束时间
     * @param limit 返回的发送者数量上限
     * @return TOP 发送者 Map
     */
    Map<Long, Long> getTopSenderCountMap(LocalDateTime beginTime, LocalDateTime endTime, int limit);

}
