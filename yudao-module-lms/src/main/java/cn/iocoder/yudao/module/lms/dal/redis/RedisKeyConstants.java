package cn.iocoder.yudao.module.lms.dal.redis;

/**
 * LMS Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 排课的签到令牌
     *
     * KEY 格式：lms:sign:token:{scheduleId}
     * VALUE 数据类型：String，JSON 格式的口令与过期时间
     */
    String SIGN_TOKEN = "lms:sign:token:%d";

    /**
     * 签到的失败次数
     *
     * KEY 格式：lms:sign:err:{scheduleId}:{userId}
     * VALUE 数据类型：String，失败次数
     */
    String SIGN_ERROR = "lms:sign:err:%d:%d";

}
