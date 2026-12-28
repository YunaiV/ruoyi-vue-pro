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
     * VALUE 数据类型：String，6 位数字口令
     */
    String SIGN_TOKEN = "lms:sign:token:%d";

}
