package cn.iocoder.yudao.module.tms.dal.redis.no;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * TMS 单号的 Redis DAO
 *
 * @author 芋道源码
 */
@Repository
public class TmsNoRedisDAO {

    /**
     * 货主编码 {@link TmsCustomerDO}
     */
    public static final String CUSTOMER_NO_PREFIX = "CU";
    /**
     * 承运商编码 {@link TmsCarrierDO}
     */
    public static final String CARRIER_NO_PREFIX = "CA";
    /**
     * 运输订单 {@link TmsOrderDO}
     */
    public static final String ORDER_NO_PREFIX = "TO";
    /**
     * 价格协议 {@link TmsPriceAgreementDO}
     */
    public static final String PRICE_AGREEMENT_NO_PREFIX = "PA";
    /**
     * 派车单 {@link TmsTripDO}
     */
    public static final String TRIP_NO_PREFIX = "TR";
    /**
     * 异常单 {@link TmsExceptionDO}
     */
    public static final String EXCEPTION_NO_PREFIX = "EX";
    /**
     * 对账单 {@link TmsStatementDO}
     */
    public static final String STATEMENT_NO_PREFIX = "ST";
    /**
     * 收付款单 {@link TmsPaymentDO}
     */
    public static final String PAYMENT_NO_PREFIX = "PM";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 生成序号，格式为 {PREFIX} + yyyyMMdd + 6 位自增
     *
     * @param prefix 前缀
     * @return 序号
     */
    public String generate(String prefix) {
        // 递增序号
        String noPrefix = prefix + DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String key = RedisKeyConstants.NO + noPrefix;
        Long no = stringRedisTemplate.opsForValue().increment(key);
        // 设置过期时间
        stringRedisTemplate.expire(key, Duration.ofDays(1L));
        return noPrefix + String.format("%06d", no);
    }

}
