package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import io.agentscope.core.a2a.agent.card.AgentCardResolver;
import io.agentscope.core.nacos.a2a.discovery.NacosAgentCardResolver;

import java.util.Properties;

/**
 * 从 Nacos 的 A2A 注册中心读取 Agent Card
 *
 * agentscope-extensions-nacos-a2a 是 optional 依赖，不随本模块传递，使用 Nacos 注册中心时在 yudao-server 引入。
 * Nacos 的类只在本类引用，{@link AiA2aClient} 先确认类存在再调用，未引入时 Well-Known 地址照常可用
 *
 * @author 芋道源码
 */
public class AiA2aNacosCardResolver {

    /**
     * 构建 Nacos 的 Agent Card 解析器；每次新建 Nacos 客户端，由调用方用完关闭
     *
     * @param config 连接配置，连接方式为 Nacos 注册中心
     * @return Agent Card 解析器
     */
    public static AgentCardResolver buildCardResolver(AiAgentDO.A2aConfig config) throws Exception {
        Properties properties = new Properties();
        properties.putAll(config.getNacosProperties());
        return new NacosAgentCardResolver(properties);
    }

}
