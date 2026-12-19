package cn.iocoder.yudao.module.trade.framework.order.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * trade 模块的交易订单组件的 Configuration
 *
 * @author LeeYan9
 * @since 2022-09-15
 */
@Configuration
@EnableConfigurationProperties(TradeOrderProperties.class)
public class TradeOrderConfig {
}
