package cn.iocoder.yudao.module.ai1.tool.skill;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 技能工具提供者：Agent 开启 Skills 且绑定了可用技能时，提供 read_skill，并在系统指令末尾追加可用技能清单
 *
 * 本次执行已有沙箱且开启文件读取时不提供：技能由沙箱同步为快照目录，通过 Read 读取、Bash 执行，技能清单由沙箱工具提供者输出；
 * 沙箱关闭文件读取时不同步快照，仍提供 read_skill
 *
 * @author 芋道源码
 */
@Component
public class AiSkillToolProvider implements AiToolProvider {

    @Resource
    private AiSkillService skillService;
    @Resource
    private AiSkillFileService skillFileService;

    @Override
    public List<AiToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 有沙箱且提供文件读取时，技能走沙箱的快照目录，不再从数据库读取；沙箱关闭了文件读取时仍由 read_skill 读取
        if (context.getSandbox() != null && context.getSandbox().isReadEnabled()) {
            return Collections.emptyList();
        }
        // 2. 没有可用技能时不提供
        if (CollUtil.isEmpty(getSkills(context))) {
            return Collections.emptyList();
        }
        // 3. 提供 read_skill，按会话用户与租户读取
        context.getToolTitles().put(AiSkillToolCallback.NAME, AiSkillToolCallback.TITLE);
        return Collections.singletonList(new AiSkillToolCallback(context.getAgent().getId(), context.getUserId(), context.getTenantId(), skillService));
    }

    @Override
    public String getSystemPrompt(AiToolContext context, List<AiToolCallback> toolCallbacks) {
        // 1. 没有提供 read_skill 时不追加
        if (CollUtil.isEmpty(toolCallbacks)) {
            return null;
        }
        // 2. 追加可用技能清单：描述取自 SKILL.md 头信息
        List<AiSkillDO> skills = getSkills(context);
        return CollUtil.isEmpty(skills) ? null : AiSkillToolCallback.buildSkillPrompt(skills,
                skillFileService.getSkillDescriptionMap(convertList(skills, AiSkillDO::getId)));
    }

    /**
     * 按会话发起用户重新取可读技能：每次装配都复核，下架、停用后自动跳过
     */
    private List<AiSkillDO> getSkills(AiToolContext context) {
        // 1. 未开启 Skills、未绑定技能时没有
        AiAgentDO agent = context.getAgent();
        if (agent.getSkillEnabled() && CollUtil.isNotEmpty(agent.getSkillIds())) {
            // 2. 按会话用户过滤出可用的技能
            return skillService.getUsableSkillList(agent, context.getUserId());
        }
        return Collections.emptyList();
    }

}
