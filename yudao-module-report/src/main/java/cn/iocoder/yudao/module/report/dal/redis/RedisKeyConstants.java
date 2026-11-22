package cn.iocoder.yudao.module.report.dal.redis;

/**
 * Report Redis Key 常量
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * UReport2 报表模板的版本号
     *
     * 模板保存、删除时更新为新的随机值，各实例据此判断本地缓存的模板定义是否过期；不设置过期时间，避免过期后误判为未修改
     *
     * KEY 格式：report:ureport2_file_version:{tenantId}:{file}
     * VALUE 数据格式：String 随机版本号
     */
    String UREPORT2_FILE_VERSION = "report:ureport2_file_version:%d:%s";

    // TODO @AI：融合到 /Users/yunai/Java/yudao-agent-report-new/ruoyi-vue-pro/yudao-module-report/src/main/java/cn/iocoder/yudao/module/report/dal/redis/RedisKeyConstants.java；DONE：AJ 分享码输错次数移到本类，命名 AJ_SHARE_VERIFY_FAIL，KEY 仍为 report:aj:share_verify_fail:{shareCode}；删除 dal/redis/ajreport/AjReportRedisKeyConstants.java，TODO 随常量移到这里
    /**
     * AJ-Report 分享码（口令）输错次数
     *
     * 第一次输错时设置过期时间；达到上限后刷新为锁定时长，锁定期间拒绝一切校验
     *
     * KEY 格式：report:aj:share_verify_fail:{shareCode}
     * VALUE 数据格式：String 输错次数
     */
    String AJ_SHARE_VERIFY_FAIL = "report:aj:share_verify_fail:%s";

}
