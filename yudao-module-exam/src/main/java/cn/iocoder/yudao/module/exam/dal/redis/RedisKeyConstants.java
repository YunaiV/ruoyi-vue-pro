package cn.iocoder.yudao.module.exam.dal.redis;

/**
 * 在线考试 Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 考场口令的错误次数
     *
     * KEY 格式：exam:password_error:{examinationId}:{userId}
     * VALUE 数据格式：String，错误次数
     * 过期时间：5 分钟，每次错误后重新计时
     */
    String PASSWORD_ERROR = "exam:password_error:%d:%d";

    /**
     * 证书编号的序号
     *
     * KEY 格式：exam:certificate_no:{tenantId}:{前缀 + 日期}
     * VALUE 数据格式：String，自增序号
     * 过期时间：2 天
     */
    String CERTIFICATE_NO = "exam:certificate_no:%d:%s";

}
