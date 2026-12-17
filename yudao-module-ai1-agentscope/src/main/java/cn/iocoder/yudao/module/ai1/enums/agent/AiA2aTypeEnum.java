package cn.iocoder.yudao.module.ai1.enums.agent;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI Agent 远端 A2A 连接方式的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiA2aTypeEnum implements ArrayValuable<Integer> {

    WELLKNOWN(1, "Well-Known 地址"), // 按「服务地址 + Agent Card 路径」读取 Agent Card
    NACOS(2, "Nacos 注册中心"); // 按 Agent 名称，从 Nacos 的 A2A 注册中心读取 Agent Card

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(AiA2aTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 连接方式
     */
    private final Integer type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isNacos(Integer type) {
        return ObjUtil.equal(NACOS.type, type);
    }

}
