package cn.iocoder.yudao.module.ai1.tool.skill;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 技能工具提供者：Agent 开启 Skills 且绑定了可用技能时，提供 read_skill，并在系统指令末尾追加可用技能清单
 *
 * @author 芋道源码
 */
@Component
public class AiSkillToolProvider implements AiToolProvider {

    @Resource
    private AiSkillService skillService;
    @Resource
    private AiSkillFileService skillFileService;

    // TODO @AI：方法内注释？
    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        if (CollUtil.isEmpty(getSkills(context))) {
            return Collections.emptyList();
        }
        context.getToolTitles().put(AiSkillToolCallback.NAME, AiSkillToolCallback.TITLE);
        return Collections.singletonList(new AiSkillToolCallback(context.getAgent().getId(), context.getUserId(), context.getTenantId(), skillService));
    }

    // TODO @AI：方法内注释？
    @Override
    public String getSystemPrompt(AiToolContext context, List<ToolCallback> toolCallbacks) {
        if (CollUtil.isEmpty(toolCallbacks)) {
            return null;
        }
        List<AiSkillDO> skills = getSkills(context);
        return CollUtil.isEmpty(skills) ? null : AiSkillToolCallback.buildSkillPrompt(skills,
                skillFileService.getSkillDescriptionMap(convertList(skills, AiSkillDO::getId)));
    }

    /**
     * 按会话发起用户重新取可读技能：每次装配都复核，下架、停用后自动跳过
     */
    // TODO @AI：方法内注释？
    private List<AiSkillDO> getSkills(AiToolContext context) {
        AiAgentDO agent = context.getAgent();
        // TODO @AI：不要取反，getSkillEnabled 一定不为空；
        if (!Boolean.TRUE.equals(agent.getSkillEnabled()) || CollUtil.isEmpty(agent.getSkillIds())) {
            return Collections.emptyList();
        }
        return skillService.getUsableSkillList(agent, context.getUserId());
    }

}
