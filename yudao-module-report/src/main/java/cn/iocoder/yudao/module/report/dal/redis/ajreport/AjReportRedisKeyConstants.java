package cn.iocoder.yudao.module.report.dal.redis.ajreport;

/**
 * AJ-Report Redis Key 常量
 *
 * @author 芋道源码
 */
public interface AjReportRedisKeyConstants {

    // TODO @AI：aj 要作为中间的一层，不要绕过；aj:sha....；
    /**
     * 分享码（口令）输错次数
     *
     * 第一次输错时设置过期时间；达到上限后刷新为锁定时长，锁定期间拒绝一切校验
     *
     * KEY 格式：report:aj_share_verify_fail:{shareCode}
     * VALUE 数据格式：String 输错次数
     */
    String SHARE_VERIFY_FAIL = "report:aj_share_verify_fail:%s";

}
