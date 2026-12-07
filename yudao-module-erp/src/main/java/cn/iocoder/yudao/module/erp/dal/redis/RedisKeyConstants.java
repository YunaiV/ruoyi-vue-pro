package cn.iocoder.yudao.module.erp.dal.redis;

/**
 * ERP Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 序号的缓存
     *
     * KEY 格式：erp:seq_no:{prefix}{yyyyMMdd}
     * VALUE 数据格式：编号自增
     */
    String NO = "erp:seq_no:";

}
