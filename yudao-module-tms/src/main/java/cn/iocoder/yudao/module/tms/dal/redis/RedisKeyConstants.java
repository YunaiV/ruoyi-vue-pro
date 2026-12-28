package cn.iocoder.yudao.module.tms.dal.redis;

/**
 * TMS Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 序号的缓存
     *
     * KEY 格式：tms:no:{prefix}，VALUE 数据格式：自增数字
     */
    String NO = "tms:no:";

}
