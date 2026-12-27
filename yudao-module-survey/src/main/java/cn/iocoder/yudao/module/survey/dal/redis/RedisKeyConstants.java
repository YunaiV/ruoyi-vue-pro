package cn.iocoder.yudao.module.survey.dal.redis;

/**
 * 问卷 Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 单 IP 在固定周期内的提交次数
     *
     * KEY 格式：survey:ip_limit:{surveyId}:{period}:{周期开始时间}:{ip}
     * VALUE 数据类型：String 次数
     * 过期时间：一个周期；不限周期时为 30 天，过期后从数据库恢复
     */
    String IP_LIMIT = "survey:ip_limit:%d:%d:%s:%s";

    /**
     * 访问密码、查询密码等凭证的校验失败次数
     *
     * KEY 格式：survey:public_fail:{scene}:{对象}
     * VALUE 数据类型：String 次数
     * 过期时间：由场景决定，单个对象为 15 分钟，整个查询页为 1 小时
     */
    String PUBLIC_FAIL = "survey:public_fail:%s:%s";

}
