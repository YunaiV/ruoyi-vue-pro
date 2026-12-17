package cn.iocoder.yudao.module.ai1.enums.session;

import cn.hutool.core.util.ObjUtil;
import com.google.common.collect.ImmutableList;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * AI 会话消息角色的枚举
 *
 * 角色是消息行的类型，不直接发给模型：用户、助手按各自的协议角色回放，上下文摘要回放时转成一条 user 消息
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSessionMessageRoleEnum {

    USER("user", "用户"),
    ASSISTANT("assistant", "助手"),
    SUMMARY("summary", "上下文摘要"); // 压缩成功后追加；对模型可见，界面按折叠卡展示

    /**
     * 普通消息的角色数组：用户、助手；历史回放、长期记忆归档、用量统计只取这些，不含上下文摘要
     */
    public static final List<String> NORMAL_ROLES = ImmutableList.of(USER.role, ASSISTANT.role);

    /**
     * 角色
     */
    private final String role;
    /**
     * 名称
     */
    private final String name;

    public static boolean isUser(String role) {
        return ObjUtil.equal(USER.role, role);
    }

    public static boolean isAssistant(String role) {
        return ObjUtil.equal(ASSISTANT.role, role);
    }

    public static boolean isSummary(String role) {
        return ObjUtil.equal(SUMMARY.role, role);
    }

}
