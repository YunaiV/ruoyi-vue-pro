package cn.iocoder.yudao.module.ai1.tool.skill;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSkillToolCallback#buildSkillPrompt} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiSkillToolCallbackTest {

    @Test
    public void testBuildSkillPrompt_usesFrontmatterDescription() {
        // 准备参数：模型说明取自 SKILL.md 头信息，缺失时回退到简介
        List<AiSkillDO> skills = ImmutableList.of(skill(1L, "a-skill", "简介 A"), skill(2L, "b-skill", "简介 B"));
        Map<Long, String> descriptions = ImmutableMap.of(1L, "模型说明 A");

        // 调用
        String prompt = AiSkillToolCallback.buildSkillPrompt(skills, descriptions);
        // 断言
        assertTrue(prompt.contains("- a-skill：模型说明 A\n"));
        assertTrue(prompt.contains("- b-skill：简介 B\n"));
        assertFalse(prompt.contains("简介 A"));
    }

    @Test
    public void testBuildSkillPrompt_longDescriptionsDoNotCrowdOthers() {
        // 准备参数：一个超长描述，不能挤掉其它技能的描述
        List<AiSkillDO> skills = new ArrayList<>();
        skills.add(skill(1L, "long-skill", StrUtil.repeat('长', 5000)));
        for (long i = 2; i <= 10; i++) {
            skills.add(skill(i, "skill-" + i, "短描述" + i));
        }

        // 调用
        String prompt = AiSkillToolCallback.buildSkillPrompt(skills, Collections.emptyMap());
        // 断言：全部名称都在，短描述完整保留，长描述被裁短，总量不超预算
        for (long i = 2; i <= 10; i++) {
            assertTrue(prompt.contains("- skill-" + i + "：短描述" + i + "\n"), prompt);
        }
        assertTrue(prompt.contains("- long-skill：长"));
        assertTrue(prompt.contains("…\n"));
        assertFalse(prompt.contains("未列出"));
        assertTrue(listLength(prompt) <= AiSkillToolCallback.SKILL_PROMPT_MAX_LENGTH, prompt);
    }

    @Test
    public void testBuildSkillPrompt_namesExceedBudget() {
        // 准备参数：名称合计就超过预算
        List<AiSkillDO> skills = new ArrayList<>();
        for (long i = 1; i <= 200; i++) {
            skills.add(skill(i, "skill-name-number-" + i, "描述"));
        }

        // 调用
        String prompt = AiSkillToolCallback.buildSkillPrompt(skills, new HashMap<>());
        // 断言：明确提示省略，且不超预算
        assertTrue(prompt.contains("清单长度受限，其余"));
        assertTrue(prompt.contains("个技能未列出"));
        assertTrue(listLength(prompt) <= AiSkillToolCallback.SKILL_PROMPT_MAX_LENGTH, prompt);
    }

    /**
     * 清单部分的长度：去掉固定的两行说明
     */
    private static int listLength(String prompt) {
        return prompt.length() - prompt.indexOf("- ");
    }

    private static AiSkillDO skill(Long id, String name, String description) {
        return new AiSkillDO().setId(id).setName(name).setDescription(description);
    }

}
