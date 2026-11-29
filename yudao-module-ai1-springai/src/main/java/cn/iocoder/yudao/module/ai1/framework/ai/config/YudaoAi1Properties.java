package cn.iocoder.yudao.module.ai1.framework.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 芋道 AI1 配置类
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = "yudao.ai1")
@Data
public class YudaoAi1Properties {

    /**
     * SKILL 技能
     */
    private Skill skill = new Skill();

    @Data
    public static class Skill {

        /**
         * 技能物化根目录，实际目录为 {root}/agent_{agentId}（Agent 编号全局唯一，无需按租户分层）；
         * 默认放在用户目录下，集群部署建议挂载共享持久卷
         */
        private String root = System.getProperty("user.home") + "/yudao-ai1/skills";

    }

}
