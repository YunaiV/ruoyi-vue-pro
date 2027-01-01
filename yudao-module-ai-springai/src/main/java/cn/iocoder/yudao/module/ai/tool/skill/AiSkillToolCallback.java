package cn.iocoder.yudao.module.ai.tool.skill;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.service.skill.AiSkillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能只读工具 read_skill(name, path?)：不传 path 读取 SKILL.md 与文件列表，传 path 读取技能内的文本文件
 *
 * 1. 每次读取都通过 {@link AiSkillService#readSkillFile(Long, Long, String, String)} 按会话用户重新校验 Agent 绑定、技能可读、文件存在
 * 2. 只读：不物化到磁盘、不执行 scripts/ 下的内容
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor
public class AiSkillToolCallback implements ToolCallback {

    /**
     * 工具名
     */
    public static final String NAME = "read_skill";
    /**
     * 工具标题
     */
    public static final String TITLE = "读取技能";

    /**
     * 可用技能清单的最大长度
     */
    public static final int SKILL_PROMPT_MAX_LENGTH = 2000;

    /**
     * 工具入参的 JSON Schema
     */
    private static final String INPUT_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"name\": { \"type\": \"string\", \"description\": \"技能名称，取自系统设定中的“可用技能”清单\" },\n"
            + "    \"path\": { \"type\": \"string\", \"description\": \"技能内文件的相对路径，例如 reference/guide.md；不传时读取 SKILL.md 与文件列表\" }\n"
            + "  },\n"
            + "  \"required\": [\"name\"]\n"
            + "}";

    private final ToolDefinition toolDefinition = ToolDefinition.builder().name(NAME)
            .description("读取技能：不传 path 时返回 SKILL.md 正文与技能内的文件列表；传 path 时读取技能内的文本文件。"
                    + "需要使用“可用技能”清单中的技能时，先调用本工具。")
            .inputSchema(INPUT_SCHEMA).build();

    /**
     * Agent 编号
     */
    private final Long agentId;
    /**
     * 会话发起用户编号：每次读取都按该用户复查技能可读范围
     */
    private final Long userId;
    /**
     * 租户编号：工具在模型线程中执行，没有租户上下文
     */
    private final Long tenantId;

    private final AiSkillService skillService;

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return call(toolInput);
    }

    @Override
    public String call(String toolInput) {
        // 1. 解析参数
        Map<String, Object> args = JsonUtils.parseMap(toolInput);
        String name = args != null ? MapUtil.getStr(args, "name") : null;
        String path = args != null ? StrUtil.emptyToNull(StrUtil.trim(MapUtil.getStr(args, "path"))) : null;

        // 2. 读取：按会话租户执行，每次都重新校验绑定、可用与文件
        try {
            return TenantUtils.execute(tenantId, () -> skillService.readSkillFile(agentId, userId, name, path));
        } catch (Exception ex) {
            log.error("[call][Agent({}) 读取技能({}) 文件({}) 失败]", agentId, name, path, ex);
            return "读取技能失败，请稍后重试";
        }
    }

    // ========== 可用技能清单 ==========

    /**
     * 清单省略提示预留的字数
     */
    private static final int OMITTED_NOTICE_RESERVE = 50;

    /**
     * 构建可用技能清单，合计不超过 {@link #SKILL_PROMPT_MAX_LENGTH} 字
     *
     * 先保证技能名称，再按剩余预算均摊给描述，描述过长的逐条裁短，避免少数长描述挤掉其他技能；
     * 名称合计就超预算时，明确提示省略的数量
     *
     * @param skills       可用技能
     * @param descriptions 模型说明，即 SKILL.md 头信息的 description，key 为技能编号；缺失时回退到技能简介
     * @return 技能清单
     */
    public static String buildSkillPrompt(List<AiSkillDO> skills, Map<Long, String> descriptions) {
        return buildSkillPrompt(skills, descriptions, "需要时先调用 read_skill 读取技能说明，再按说明传入 path 读取所需文件，只读取必要的内容。");
    }

    /**
     * 构建可用技能清单，使用指定的使用说明；例如说沙箱中改为从技能快照目录读取、执行
     *
     * @param skills       可用技能
     * @param descriptions 模型说明，key 为技能编号
     * @param instruction  清单前的使用说明（一行）
     * @return 技能清单
     */
    public static String buildSkillPrompt(List<AiSkillDO> skills, Map<Long, String> descriptions, String instruction) {
        // 1. 先放名称：全部放得下则不预留省略提示，否则预留后截断
        int used = 0;
        List<AiSkillDO> listed = new ArrayList<>();
        for (AiSkillDO skill : skills) {
            int need = ("- " + skill.getName() + "\n").length();
            if (used + need > SKILL_PROMPT_MAX_LENGTH) {
                listed.clear();
                used = 0;
                break;
            }
            used += need;
            listed.add(skill);
        }
        int omitted = 0;
        int budget = SKILL_PROMPT_MAX_LENGTH;
        if (listed.size() < skills.size()) {
            budget -= OMITTED_NOTICE_RESERVE;
            for (AiSkillDO skill : skills) {
                int need = ("- " + skill.getName() + "\n").length();
                if (used + need > budget) {
                    break;
                }
                used += need;
                listed.add(skill);
            }
            omitted = skills.size() - listed.size();
        }

        // 2. 剩余预算按描述长度由短到长均摊：短描述全文保留，长描述分得余量
        Map<Long, String> lines = new HashMap<>();
        List<AiSkillDO> sorted = new ArrayList<>(listed);
        sorted.sort(Comparator.comparingInt(skill -> descriptionOf(skill, descriptions).length()));
        int remaining = budget - used;
        for (int i = 0; i < sorted.size(); i++) {
            AiSkillDO skill = sorted.get(i);
            String description = descriptionOf(skill, descriptions);
            int allowed = Math.min(description.length() + 1, remaining / (sorted.size() - i)); // 含“：”
            String suffix = "";
            if (!description.isEmpty() && allowed > 1) {
                suffix = "：" + (description.length() + 1 <= allowed ? description
                        : description.substring(0, Math.max(0, allowed - 2)) + "…");
            }
            remaining -= suffix.length();
            lines.put(skill.getId(), "- " + skill.getName() + suffix + "\n");
        }

        // 3. 按原顺序输出
        StringBuilder skillList = new StringBuilder();
        for (AiSkillDO skill : listed) {
            skillList.append(lines.get(skill.getId()));
        }
        if (omitted > 0) {
            skillList.append(StrUtil.format("- （清单长度受限，其余 {} 个技能未列出）\n", omitted));
        }
        return "## 可用技能\n" + instruction + "\n" + skillList;
    }

    /**
     * 获得技能的模型说明：优先取 SKILL.md 头信息，缺失时回退到技能简介，并把换行替换为空格
     */
    private static String descriptionOf(AiSkillDO skill, Map<Long, String> descriptions) {
        String description = descriptions != null ? descriptions.get(skill.getId()) : null;
        return StrUtil.trim(StrUtil.replaceChars(StrUtil.blankToDefault(description, StrUtil.nullToEmpty(skill.getDescription())),
                new char[]{'\r', '\n'}, " "));
    }

}
