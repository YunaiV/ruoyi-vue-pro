package cn.iocoder.yudao.module.statistics.service.infra;

import java.time.LocalDateTime;

/**
 * API 访问日志的统计 Service 接口
 *
 * @author owen
 */
public interface ApiAccessLogStatisticsService {

    /**
     * 查询活跃用户数量
     *
     * @param userType  用户类型
     * @param beginTime 起始时间
     * @param endTime   截止时间
     * @return 活跃用户数量
     */
    Integer getUserCount(Integer userType, LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询访问 IP 数量
     *
     * @param userType  用户类型
     * @param beginTime 起始时间
     * @param endTime   截止时间
     * @return 访问 IP 数量
     */
    Integer getIpCount(Integer userType, LocalDateTime beginTime, LocalDateTime endTime);

}
