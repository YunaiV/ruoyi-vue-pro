package cn.iocoder.yudao.module.ai1.framework.ai.core.webserch;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 联网搜索平台的枚举
 *
 * 配置项 yudao.ai1.web-search.platform 填小写即可，例如 deepseek
 *
 * @author 芋道源码
 */
@Getter
@RequiredArgsConstructor
public enum AiWebSearchPlatformEnum {

    DEEPSEEK("DeepSeek"), // 搜索 + 网页读取，默认
    BOCHA("博查"), // 搜索 + 网页读取
    BAIDU("百度"), // 只有搜索，使用千帆的 API Key
    PARALLEL("Parallel"), // 搜索 + 网页读取，匿名访问 MCP，无需 API Key
    KEENABLE("Keenable"), // 搜索 + 网页读取，未配置 API Key 时匿名访问
    BRAVE("Brave"); // 只有搜索，使用 Brave Search API 的订阅 Token

    /**
     * 名字
     */
    private final String name;

}
