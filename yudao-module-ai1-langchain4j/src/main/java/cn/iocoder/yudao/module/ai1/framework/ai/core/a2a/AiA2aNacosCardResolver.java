package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import com.alibaba.nacos.api.ai.AiFactory;
import com.alibaba.nacos.api.ai.AiService;
import com.alibaba.nacos.api.ai.model.a2a.AgentCardDetailInfo;
import org.a2aproject.sdk.grpc.utils.JSONRPCUtils;
import org.a2aproject.sdk.grpc.utils.ProtoUtils;
import org.a2aproject.sdk.spec.AgentCard;
import lombok.extern.slf4j.Slf4j;

import java.util.Properties;

/**
 * 从 Nacos 的 A2A 注册中心读取 Agent Card
 *
 * nacos-client 是 optional 依赖，不随本模块传递，使用 Nacos 注册中心时在 yudao-server 引入。
 * Nacos 的类只在本类引用，{@link AiA2aClient} 先确认类存在再调用，未引入时 Well-Known 地址照常可用
 *
 * @author 芋道源码
 */
@Slf4j
public class AiA2aNacosCardResolver {

    /**
     * 按 Agent 名称读取 Agent Card；每次新建 Nacos 客户端，用完关闭
     *
     * @param config 连接配置，连接方式为 Nacos 注册中心
     * @return Agent Card
     */
    public static AgentCard getAgentCard(AiAgentDO.A2aConfig config) throws Exception {
        Properties properties = new Properties();
        properties.putAll(config.getNacosProperties());
        AiService aiService = AiFactory.createAiService(properties);
        try {
            AgentCardDetailInfo card = aiService.getAgentCard(config.getAgentName());
            if (card == null) {
                throw new IllegalStateException("Nacos 中没有名为 " + config.getAgentName() + " 的 Agent");
            }
            return toAgentCard(card);
        } finally {
            try {
                aiService.shutdown();
            } catch (Exception e) {
                log.warn("[getAgentCard][Nacos 客户端关闭失败：{}]", e.getMessage());
            }
        }
    }

    /** 将注册中心的卡片转换为 SDK 使用的协议对象。 */
    static AgentCard toAgentCard(AgentCardDetailInfo card) throws Exception {
        // Nacos 返回的卡片可能带注册中心扩展字段，按 SDK 的 Agent Card 解析规则忽略
        org.a2aproject.sdk.grpc.AgentCard.Builder builder = org.a2aproject.sdk.grpc.AgentCard.newBuilder();
        JSONRPCUtils.parseJsonString(JsonUtils.toJsonString(card), builder, "", true);
        return ProtoUtils.FromProto.agentCard(builder);
    }

}
