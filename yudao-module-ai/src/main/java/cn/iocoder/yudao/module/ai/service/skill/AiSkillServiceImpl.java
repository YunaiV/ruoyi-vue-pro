package cn.iocoder.yudao.module.ai.service.skill;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.dal.mysql.skill.AiSkillMapper;
import cn.iocoder.yudao.module.ai.dal.redis.skill.AiSkillLockRedisDAO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiSkillUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 技能 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiSkillServiceImpl implements AiSkillService {

    /**
     * 单次返回给模型的最大字数，超出截断
     */
    static final int READ_CONTENT_MAX_LENGTH = 16000;

    /**
     * 导入技能的默认版本
     */
    private static final String DEFAULT_VERSION = "1.0.0";

    /**
     * 生成、优化 SKILL.md 的系统提示词
     */
    private static final String DRAFT_SYSTEM_PROMPT = """
            你是技能（Skill）文档的撰写助手。请输出一份完整的 SKILL.md，只输出文档本身，不要使用代码块包裹，也不要附加解释。
            要求：
            1. 文档以 YAML 头信息开头，格式为：
            ---
            name: <技能名称，必须与给定名称完全一致>
            description: <一行文字，说明技能做什么、何时使用；模型仅凭这一行决定是否读取本技能>
            ---
            2. 头信息之后是 Markdown 正文，写清适用场景、步骤、输出格式与注意事项；需要引用资料时用相对路径，例如 reference/guide.md。
            3. 只读文本技能，不要要求执行脚本或命令；总长度不超过 8000 字。""";

    @Resource
    private AiSkillMapper skillMapper;

    @Resource
    private AiSkillFileService skillFileService;
    @Resource
    private AiModelService modelService;
    // TODO @AI：增加 lock 是不是可以过度了，看看尽量去掉吧；
    @Resource
    private AiSkillLockRedisDAO skillLockRedisDAO;
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;

    // ========== 我的 ==========

    @Override
    public Long createSkillMy(AiSkillSaveReqVO createReqVO, Long userId) {
        // 简介保持单行，作为 SKILL.md 头信息 description 的初始值；所有者取自登录用户，默认私有
        AiSkillDO skill = BeanUtils.toBean(createReqVO, AiSkillDO.class, o -> o.setId(null)
                .setDescription(AiSkillFileServiceImpl.toFrontmatterValue(createReqVO.getDescription()))
                .setUserId(userId).setPublicStatus(false));
        return createSkillWithFiles(skill, skillFileService::createDefaultSkillFileList);
    }

    @Override
    public Long importSkillMy(byte[] zip, Long userId) {
        // 1. 先校验整包，通过后才进入加锁事务
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip);

        // 2. 与在线新建共用一次事务写技能与文件
        AiSkillDO skill = AiSkillDO.builder().name(parsed.name()).description(parsed.description())
                .version(DEFAULT_VERSION).status(CommonStatusEnum.ENABLE.getStatus())
                .userId(userId).publicStatus(false).build();
        return createSkillWithFiles(skill, created -> skillFileService.createImportedSkillFileList(created, parsed));
    }

    /**
     * 在所有者名称锁内，用一次事务校验名称唯一、写技能与文件，保证并发下不出现同名
     */
    private Long createSkillWithFiles(AiSkillDO skill, Consumer<AiSkillDO> createFiles) {
        return skillLockRedisDAO.lockOwner(skill.getUserId(), () -> transactionTemplate.execute(status -> {
            validateSkillNameUnique(skill.getUserId(), skill.getName());
            skillMapper.insert(skill);
            createFiles.accept(skill);
            return skill.getId();
        }));
    }

    @Override
    public void updateSkillMy(AiSkillSaveReqVO updateReqVO, Long userId) {
        // 名称创建后不可修改；公开后本人仍可更新
        // TODO @AI：方法内注释
        validateSkillOwner(updateReqVO.getId(), userId);
        // TODO @AI：方法内注释
        skillMapper.updateById(new AiSkillDO().setId(updateReqVO.getId())
                .setDescription(AiSkillFileServiceImpl.toFrontmatterValue(updateReqVO.getDescription()))
                .setVersion(updateReqVO.getVersion()).setStatus(updateReqVO.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSkillMy(Long id, Long userId) {
        // 1.1 校验归属
        validateSkillOwner(id, userId);
        // 1.2 校验没有被 Agent 使用
        if (agentService.getAgentCountBySkillIds(Collections.singleton(id)) > 0) {
            throw exception(SKILL_USED_BY_AGENT);
        }

        // 2. 删除技能及其文件
        skillMapper.deleteById(id);
        skillFileService.deleteSkillFileListBySkillId(id);
    }

    @Override
    public AiSkillDO validateSkillOwner(Long id, Long userId) {
        AiSkillDO skill = validateSkillExists(id);
        // 归属为空的旧技能不授予任何普通用户权限
        if (skill.getUserId() == null || ObjUtil.notEqual(skill.getUserId(), userId)) {
            throw exception(SKILL_NOT_OWNER);
        }
        return skill;
    }

    @Override
    public AiSkillDO validateSkillReadable(Long id, Long userId, boolean reviewer) {
        AiSkillDO skill = validateSkillExists(id);
        if (reviewer || (skill.getUserId() != null && ObjUtil.equal(skill.getUserId(), userId))
                || (Boolean.TRUE.equals(skill.getPublicStatus()) && CommonStatusEnum.isEnable(skill.getStatus()))) {
            return skill;
        }
        throw exception(SKILL_NOT_OWNER);
    }

    private void validateSkillNameUnique(Long userId, String name) {
        if (CollUtil.isNotEmpty(skillMapper.selectListByOwnerAndName(userId, name))) {
            throw exception(SKILL_NAME_DUPLICATE, name);
        }
    }

    // ========== 公开与管理 ==========

    @Override
    public void updateSkillPublicStatus(Long id, Boolean publicStatus) {
        // TODO @AI：方法内注释
        validateSkillExists(id);
        // TODO @AI：方法内注释
        if (!Boolean.TRUE.equals(publicStatus)) {
            skillMapper.updateById(new AiSkillDO().setId(id).setPublicStatus(false));
            return;
        }

        // TODO @AI：方法内注释
        // 公开：广场范围内串行校验同名
        skillLockRedisDAO.lockPlaza(() -> transactionTemplate.execute(status -> {
            AiSkillDO skill = validateSkillExists(id);
            if (CollUtil.isNotEmpty(skillMapper.selectListPublicByName(skill.getName(), id))) {
                throw exception(SKILL_NAME_PLAZA_DUPLICATE, skill.getName());
            }
            skillMapper.updateById(new AiSkillDO().setId(id).setPublicStatus(true));
            return null;
        }));
    }

    @Override
    public AiSkillDO getSkill(Long id) {
        return skillMapper.selectById(id);
    }

    @Override
    public AiSkillDO validateSkillExists(Long id) {
        AiSkillDO skill = skillMapper.selectById(id);
        if (skill == null) {
            throw exception(SKILL_NOT_EXISTS);
        }
        return skill;
    }

    @Override
    public PageResult<AiSkillDO> getSkillPage(AiSkillPageReqVO pageReqVO) {
        return skillMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiSkillDO> getSkillList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return skillMapper.selectByIds(ids);
    }

    // ========== Agent 绑定 ==========

    @Override
    public List<AiSkillDO> getUsableSkillList(Long userId) {
        return skillMapper.selectListByStatusAndOwnerOrPublic(CommonStatusEnum.ENABLE.getStatus(), userId);
    }

    @Override
    public void validateSkillListUsable(Collection<Long> ids, Long userId) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 查询时按当前租户过滤，其它租户的技能视为不存在
        List<AiSkillDO> skills = skillMapper.selectByIds(ids);
        for (Long id : ids) {
            AiSkillDO skill = CollUtil.findOne(skills, item -> ObjUtil.equal(item.getId(), id));
            if (skill == null || !isSkillUsable(skill, userId)) {
                throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "技能", skill != null ? skill.getName() : id);
            }
        }
    }

    // ========== 对话 ==========

    @Override
    public List<AiSkillDO> getUsableSkillList(AiAgentDO agent, Long userId) {
        if (agent == null || CollUtil.isEmpty(agent.getSkillIds())) {
            return Collections.emptyList();
        }
        // 已删除、停用、取消公开且不属于会话用户的技能自动跳过
        List<AiSkillDO> skills = filterList(getSkillList(agent.getSkillIds()), skill -> isSkillUsable(skill, userId));
        // 同名歧义（例如说本人与广场的技能重名）的技能一律不可用，避免模型按名称读到错误的技能
        Map<String, Long> nameCounts = new HashMap<>();
        skills.forEach(skill -> nameCounts.merge(skill.getName(), 1L, Long::sum));
        return filterList(skills, skill -> {
            boolean ambiguous = nameCounts.get(skill.getName()) > 1;
            if (ambiguous) {
                log.warn("[getUsableSkillList][Agent({}) 的技能({}) 名称({})存在歧义，已跳过]", agent.getId(), skill.getId(), skill.getName());
            }
            return !ambiguous;
        });
    }

    @Override
    public String readSkillFile(Long agentId, Long userId, String skillName, String path) {
        // 1.1 校验参数
        if (StrUtil.isBlank(skillName)) {
            return "参数 name 不能为空，请传入“可用技能”清单中的技能名称";
        }
        // 1.2 校验技能：Agent 仍开启并绑定该技能，技能仍对会话用户可用；名称按获准的技能解析
        AiAgentDO agent = agentService.getAgent(agentId);
        AiSkillDO skill = null;
        if (agent != null && CommonStatusEnum.isEnable(agent.getStatus()) && Boolean.TRUE.equals(agent.getSkillEnabled())) {
            skill = CollUtil.findOne(getUsableSkillList(agent, userId),
                    item -> item.getName().equals(skillName.trim()));
        }
        if (skill == null) {
            return StrUtil.format("技能({})已停用或不可用", skillName);
        }

        // 2. 读取：未指定路径时读取 SKILL.md；文件列表放在正文前面，正文过长截断时仍能看到，便于模型按需继续读取
        String result;
        if (StrUtil.isEmpty(path)) {
            result = skillFileService.readSkillFile(skill, AiSkillFileDO.NAME_SKILL);
            List<String> paths = filterList(skillFileService.getSkillFilePathList(skill.getId()),
                    item -> ObjUtil.notEqual(item, AiSkillFileDO.NAME_SKILL));
            if (CollUtil.isNotEmpty(paths)) {
                result = "技能内的其它文件（需要时传入 path 再次调用 read_skill 读取）：\n- " + String.join("\n- ", paths)
                        + "\n\n---\n" + result;
            }
        } else {
            result = skillFileService.readSkillFile(skill, path);
        }

        // 3. 超长截断，并明确提示
        if (result.length() > READ_CONTENT_MAX_LENGTH) {
            result = result.substring(0, READ_CONTENT_MAX_LENGTH) + StrUtil.format(
                    "\n\n[内容过长已截断：共 {} 字，本次仅返回前 {} 字]", result.length(), READ_CONTENT_MAX_LENGTH);
        }
        return result;
    }

    private static boolean isSkillUsable(AiSkillDO skill, Long userId) {
        return AiCommonUtils.isResourceUsable(skill.getStatus(), skill.getPublicStatus(), skill.getUserId(), userId);
    }

    // ========== AI 生成 ==========

    @Override
    public String generateSkillDraft(Long userId, AiSkillDraftReqVO reqVO) {
        // 1. 校验归属
        AiSkillDO skill = validateSkillOwner(reqVO.getSkillId(), userId);

        // 2. 构建提示词：带当前内容为优化，否则为生成
        boolean optimize = StrUtil.isNotBlank(reqVO.getContent());
        StringBuilder user = new StringBuilder();
        user.append("技能名称：").append(skill.getName()).append('\n');
        user.append("技能简介：").append(StrUtil.blankToDefault(skill.getDescription(), "（无）")).append('\n');
        if (optimize) {
            user.append("\n当前 SKILL.md：\n").append(reqVO.getContent()).append("\n\n请按下面的方向优化，并输出修改后的完整 SKILL.md：\n")
                    .append(StrUtil.blankToDefault(reqVO.getRequirement(), "改进结构与表述，使说明更清晰、可执行"));
        } else {
            user.append("\n请根据下面的需求，生成完整的 SKILL.md：\n")
                    .append(StrUtil.blankToDefault(reqVO.getRequirement(), "根据技能名称与简介合理补全"));
        }

        // 3. 同步调用默认对话模型；失败时抛出业务异常，由前端保留草稿
        String content;
        try {
            AiModelDO model = modelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            ChatModel chatModel = modelService.getChatModel(model.getId());
            ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                    model.getModel(), model.getTemperature(), model.getMaxTokens());
            Prompt prompt = new Prompt(Arrays.asList(new SystemMessage(DRAFT_SYSTEM_PROMPT),
                    new UserMessage(user.toString())), options);
            ChatResponse response = chatModel.call(prompt);
            content = AiChatUtils.getChatResponseContent(response);
        } catch (Exception ex) {
            log.error("[generateSkillDraft][userId({}) skillId({}) 生成失败]", userId, skill.getId(), ex);
            throw exception(SKILL_DRAFT_FAIL);
        }
        content = normalizeDraft(skill, content);
        if (StrUtil.isBlank(content) || StrUtil.byteLength(content, StandardCharsets.UTF_8) > AiSkillUtils.FILE_SIZE_MAX) {
            throw exception(SKILL_DRAFT_FAIL);
        }
        return content;
    }

    /**
     * 规范化模型输出：去掉整篇外层的代码块围栏；缺少头信息时补上，name 固定为技能名称
     */
    // TODO @AI：可以使用 aiutils 里面的库，简化下么？
    static String normalizeDraft(AiSkillDO skill, String content) {
        String text = StrUtil.trim(content);
        if (StrUtil.isBlank(text)) {
            return null;
        }
        if (text.startsWith("```")) {
            int firstLine = text.indexOf('\n');
            text = firstLine < 0 ? "" : text.substring(firstLine + 1);
            text = StrUtil.trim(StrUtil.removeSuffix(StrUtil.trim(text), "```"));
        }
        if (!text.startsWith("---")) {
            text = "---\nname: " + skill.getName() + "\ndescription: "
                    + AiSkillFileServiceImpl.toFrontmatterValue(skill.getDescription()) + "\n---\n\n" + text;
        }
        return text + "\n";
    }

}
