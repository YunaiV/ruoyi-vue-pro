package cn.iocoder.yudao.module.ai.service.skill;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillDraftOptimizeReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillImportGitReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillImportGitRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillImportZipPreviewRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.dal.mysql.skill.AiSkillMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiSkillUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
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
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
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
    private static final String DRAFT_SYSTEM_PROMPT = "你为 Agent 编写技能说明书 SKILL.md。Agent 对话时只先看到技能名称和 description，用来判断是否启用本技能；\n"
            + "启用后才读取正文，并按正文决定怎么做、交付什么。请围绕这种用法来写。\n"
            + "\n"
            + "只输出完整的 SKILL.md：不加任何解释，也不要用代码块包裹全文。文档以头信息开头：\n"
            + "---\n"
            + "name: <与请求中的技能名称完全相同>\n"
            + "description: <写在一行内：完成什么任务，以及用户提出哪些请求、出现哪些信号时应启用>\n"
            + "---\n"
            + "\n"
            + "正文是写给 Agent 的执行指令，用祈使句。按任务的复杂度组织，不必套固定模板：简单任务几段即可；\n"
            + "复杂任务只为真正改变做法的分支写“如果……就……”。正文需要讲清：\n"
            + "- 何时用、何时不用：与本技能容易混淆的相邻任务要点明。\n"
            + "- 需要的输入：缺了哪项就无法开始、应向用户问什么；输入互相冲突时，先确认以哪一项为准。\n"
            + "- 怎么做：按实际顺序给出可执行的动作，以及判断每一步已完成的标准。\n"
            + "- 交付什么：结果的结构或格式；事实与推断分开写。\n"
            + "- 做不到时：结果无法确认时，说明已有依据、未完成的部分和下一步建议。\n"
            + "\n"
            + "约束：\n"
            + "- 这是只读的文本技能：不要让 Agent 执行脚本或命令，也不要假设有请求中未提供的工具；scripts/ 下的文件只作为文本参考。\n"
            + "- 引用技能内的文件时，只使用请求中“技能内已有文件”列出的相对路径；没有合适的文件就不引用，不要虚构路径。\n"
            + "- 不编造业务规则、数据、外部资料，或技能并不具备的能力；信息不足时，在正文中写明需要用户补充什么。\n"
            + "- 全文不超过 8000 字，宁可简短，不写空泛的套话。\n"
            + "\n"
            + "生成时：依据技能名称、简介和需求，写出可以直接使用的最小完整版本。\n"
            + "改写时：以用户的优化方向为准，尽量只改涉及的部分；保留原文的业务事实、约束，以及仍然有效的示例与引用；\n"
            + "可以合并重复的说明，删除指向已不存在文件的引用；name 保持不变。";

    @Resource
    private AiSkillMapper skillMapper;

    @Resource
    private AiSkillFileService skillFileService;
    @Resource
    private AiModelService modelService;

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
    public Long importSkillZipMy(byte[] zip, Long userId, boolean overwrite, boolean updatePermission) {
        // 1. 校验并解析整包（在事务之外）：名称、简介取自 SKILL.md 头信息
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip);

        // 2. 写入技能与文件
        return saveImportedSkill(parsed, userId, overwrite, updatePermission);
    }

    @Override
    public AiSkillImportZipPreviewRespVO previewSkillZipImportMy(byte[] zip, Long userId) {
        // 1. 校验并解析整包：与导入是同一套校验
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseZip(zip);

        // 2. 拼接解析结果：预览时还不知道是否覆盖，未指定版本时按新建返回默认版本
        AiSkillUtils.ParsedFile skillMd = CollUtil.findOne(parsed.files(),
                file -> AiSkillFileDO.NAME_SKILL.equals(file.path()));
        return new AiSkillImportZipPreviewRespVO().setName(parsed.name()).setDescription(parsed.description())
                .setVersion(ObjUtil.defaultIfNull(parsed.version(), DEFAULT_VERSION))
                .setFileCount(parsed.files().size()).setDirectoryCount(parsed.directories().size())
                .setContent(skillMd.content())
                .setExists(CollUtil.isNotEmpty(getSameNameSkillList(userId, parsed.name())));
    }

    @Override
    public AiSkillImportGitRespVO importSkillGitMy(AiSkillImportGitReqVO importReqVO, Long userId, boolean updatePermission) {
        // 1. 拉取并解析（在事务之外）：访问令牌只在这次拉取里使用
        AiSkillUtils.GitFetchResult fetched = AiSkillUtils.fetchGit(importReqVO.getUrl(), importReqVO.getBranch(),
                importReqVO.getDirectory(), importReqVO.getToken());
        AiSkillUtils.ParsedSkill parsed = AiSkillUtils.parseFiles(fetched.files());

        // 2. 写入技能与文件
        Long id = saveImportedSkill(parsed, userId, Boolean.TRUE.equals(importReqVO.getOverwrite()), updatePermission);
        return new AiSkillImportGitRespVO().setId(id).setName(parsed.name()).setFileCount(parsed.files().size())
                .setSkippedCount(fetched.skippedCount()).setSkippedPaths(fetched.skippedPaths());
    }

    /**
     * 写入导入的技能与文件，任一失败整体回滚
     *
     * 覆盖：我已有同名技能时，保留编号、状态、公开状态与 Agent 的绑定，替换简介、版本与全部文件；覆盖属于修改，另需更新权限。
     * 没有同名技能、或不覆盖时新建一个，默认私有、启用。头信息未指定版本时，新建用默认版本，覆盖保留原值
     *
     * @param parsed           解析结果
     * @param userId           用户编号
     * @param overwrite        是否覆盖我已有的同名技能
     * @param updatePermission 是否拥有技能更新权限
     * @return 编号
     */
    private Long saveImportedSkill(AiSkillUtils.ParsedSkill parsed, Long userId, boolean overwrite, boolean updatePermission) {
        // 情况一：覆盖我已有的同名技能；确实有同名技能要覆盖时才校验更新权限
        List<AiSkillDO> exists = overwrite ? getSameNameSkillList(userId, parsed.name()) : Collections.emptyList();
        if (!exists.isEmpty() && !updatePermission) {
            throw exception(FORBIDDEN);
        }
        if (exists.size() > 1) {
            throw exception(SKILL_IMPORT_INVALID,
                    StrUtil.format("你有 {} 个名为 {} 的技能，无法确定覆盖哪一个；请先删除多余的，或不勾选覆盖", exists.size(), parsed.name()));
        }
        if (exists.size() == 1) {
            AiSkillDO skill = exists.get(0);
            return transactionTemplate.execute(status -> {
                // 版本：头信息里没有写时保留原来的
                skillMapper.updateById(new AiSkillDO().setId(skill.getId()).setDescription(parsed.description())
                        .setVersion(parsed.version()));
                skillFileService.deleteSkillFileListBySkillId(skill.getId());
                skillFileService.createImportedSkillFileList(skill, parsed);
                return skill.getId();
            });
        }
        // 情况二：新建
        AiSkillDO skill = AiSkillDO.builder().name(parsed.name()).description(parsed.description())
                .version(ObjUtil.defaultIfNull(parsed.version(), DEFAULT_VERSION)).status(CommonStatusEnum.ENABLE.getStatus())
                .userId(userId).publicStatus(false).build();
        return createSkillWithFiles(skill, created -> skillFileService.createImportedSkillFileList(created, parsed));
    }

    /**
     * 获得我名称完全相同的技能：MySQL 默认排序规则比较时忽略大小写，查询后再按原名精确过滤，避免把 foo 覆盖到 Foo
     */
    private List<AiSkillDO> getSameNameSkillList(Long userId, String name) {
        return filterList(skillMapper.selectListByUserIdAndName(userId, name), skill -> name.equals(skill.getName()));
    }

    /**
     * 用一次事务写入技能与文件，任一失败整体回滚；名称允许重复
     */
    private Long createSkillWithFiles(AiSkillDO skill, Consumer<AiSkillDO> createFiles) {
        return transactionTemplate.execute(status -> {
            skillMapper.insert(skill);
            createFiles.accept(skill);
            return skill.getId();
        });
    }

    @Override
    public void updateSkillMy(AiSkillSaveReqVO updateReqVO, Long userId) {
        // 1. 校验归属：公开后本人仍可更新
        validateSkillOwner(updateReqVO.getId(), userId);

        // 2. 更新：名称创建后不可修改，只更新简介、版本、状态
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
        // 只有所有者可操作
        if (skill.getUserId() == null || ObjUtil.notEqual(skill.getUserId(), userId)) {
            throw exception(SKILL_NOT_OWNER);
        }
        return skill;
    }

    @Override
    public AiSkillDO validateSkillReadable(Long id, Long userId, boolean reviewer) {
        AiSkillDO skill = validateSkillExists(id);
        if (reviewer || (skill.getUserId() != null && ObjUtil.equals(skill.getUserId(), userId))
                || (Boolean.TRUE.equals(skill.getPublicStatus()) && CommonStatusEnum.isEnable(skill.getStatus()))) {
            return skill;
        }
        // 无读权限时按不存在处理，不暴露他人私有技能是否存在
        throw exception(SKILL_NOT_EXISTS);
    }

    // ========== 公开与管理 ==========

    @Override
    public void updateSkillPublicStatus(Long id, Boolean publicStatus) {
        // 1. 校验存在
        validateSkillExists(id);

        // 2. 更新：允许与已公开的技能重名；下架保留 Agent 引用
        skillMapper.updateById(new AiSkillDO().setId(id).setPublicStatus(Boolean.TRUE.equals(publicStatus)));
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
        validateSkillList(ids, skill -> isSkillUsable(skill, userId));
    }

    @Override
    public void validateSkillListPublic(Collection<Long> ids) {
        validateSkillList(ids, skill -> AiCommonUtils.isResourcePublic(skill.getStatus(), skill.getPublicStatus()));
    }

    /**
     * 逐个校验技能存在且满足条件；不满足时抛出资源不可用
     */
    @VisibleForTesting
    void validateSkillList(Collection<Long> ids, Predicate<AiSkillDO> predicate) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 查询时按当前租户过滤，其它租户的技能视为不存在
        List<AiSkillDO> skills = skillMapper.selectByIds(ids);
        for (Long id : ids) {
            AiSkillDO skill = CollUtil.findOne(skills, item -> ObjUtil.equals(item.getId(), id));
            if (skill == null || !predicate.test(skill)) {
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
        // 同名歧义（例如说本人与市场的技能重名）的技能一律不可用，避免模型按名称读到错误的技能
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
        if (agent != null && CommonStatusEnum.isEnable(agent.getStatus()) && agent.getSkillEnabled()) {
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
            List<String> paths = getOtherFilePathList(skill.getId());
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

    /**
     * 技能是否可被该用户使用：启用，且已公开或属于该用户
     */
    private static boolean isSkillUsable(AiSkillDO skill, Long userId) {
        return AiCommonUtils.isResourceUsable(skill.getStatus(), skill.getPublicStatus(), skill.getUserId(), userId);
    }

    /**
     * 查询技能内除 SKILL.md 以外的文件路径
     */
    private List<String> getOtherFilePathList(Long skillId) {
        return filterList(skillFileService.getSkillFilePathList(skillId),
                path -> ObjUtil.notEqual(path, AiSkillFileDO.NAME_SKILL));
    }

    // ========== AI 生成 ==========

    @Override
    public String generateSkillDraft(Long userId, AiSkillDraftReqVO reqVO) {
        // 1. 校验归属
        AiSkillDO skill = validateSkillOwner(reqVO.getSkillId(), userId);

        // 2. 生成草稿：不参考当前内容
        StringBuilder user = buildDraftUserMessage(skill, "生成新的 SKILL.md");
        user.append("\n需求：\n").append(StrUtil.blankToDefault(reqVO.getRequirement(), "根据技能名称与简介合理补全"));
        return callDraftModel(userId, skill, user.toString());
    }

    @Override
    public String optimizeSkillDraft(Long userId, AiSkillDraftOptimizeReqVO reqVO) {
        // 1. 校验归属
        AiSkillDO skill = validateSkillOwner(reqVO.getSkillId(), userId);

        // 2. 生成草稿：基于当前内容
        StringBuilder user = buildDraftUserMessage(skill, "优化或改写当前的 SKILL.md");
        user.append("\n优化方向：\n").append(StrUtil.blankToDefault(reqVO.getRequirement(), "让说明更清晰、更简短，便于 Agent 直接执行"))
                .append("\n\n当前 SKILL.md：\n").append(reqVO.getContent());
        return callDraftModel(userId, skill, user.toString());
    }

    /**
     * 构建草稿的用户消息：只提供本次任务与技能信息，规则统一放在系统提示词
     */
    private StringBuilder buildDraftUserMessage(AiSkillDO skill, String task) {
        List<String> paths = getOtherFilePathList(skill.getId());
        StringBuilder user = new StringBuilder();
        user.append("任务：").append(task).append('\n');
        user.append("技能名称：").append(skill.getName()).append('\n');
        user.append("技能简介：").append(StrUtil.blankToDefault(skill.getDescription(), "（无）")).append('\n');
        user.append("技能内已有文件：").append(CollUtil.isEmpty(paths) ? "（无）" : String.join("、", paths)).append('\n');
        return user;
    }

    /**
     * 同步调用默认对话模型生成草稿，并规范化输出；失败时抛出业务异常，由前端保留草稿
     */
    private String callDraftModel(Long userId, AiSkillDO skill, String user) {
        String content;
        try {
            AiModelDO model = modelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            ChatModel chatModel = modelService.getChatModel(model.getId());
            ChatOptions options = AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                    model.getModel(), model.getTemperature(), model.getMaxOutputTokens());
            Prompt prompt = new Prompt(Arrays.asList(new SystemMessage(DRAFT_SYSTEM_PROMPT),
                    new UserMessage(user)), options);
            ChatResponse response = chatModel.call(prompt);
            content = AiChatUtils.getChatResponseContent(response);
        } catch (Exception ex) {
            log.error("[callDraftModel][userId({}) skillId({}) 生成失败]", userId, skill.getId(), ex);
            throw exception(SKILL_DRAFT_FAIL);
        }
        content = normalizeDraft(skill, content);
        if (StrUtil.isBlank(content) || StrUtil.byteLength(content, StandardCharsets.UTF_8) > AiSkillUtils.FILE_SIZE_MAX) {
            throw exception(SKILL_DRAFT_FAIL);
        }
        return content;
    }

    /**
     * 规范化模型输出：去掉包裹整篇的代码块围栏，正文内的代码块保持不变；
     * 仅在缺少头信息时，补上以技能名称为 name 的头信息；已有头信息时原样保留，不改写其中的 name
     *
     * AiCommonUtils 中没有语义相符的方法（normalizeMemoryMarkdown 会改写标题与列表），所以直接使用 Hutool
     */
    static String normalizeDraft(AiSkillDO skill, String content) {
        // 1. 去掉包裹整篇的代码块围栏，例如 ```markdown 开头、``` 结尾
        String text = StrUtil.trim(content);
        if (StrUtil.startWith(text, "```")) {
            text = StrUtil.trim(StrUtil.removeSuffix(StrUtil.trim(StrUtil.subAfter(text, '\n', false)), "```"));
        }
        if (StrUtil.isBlank(text)) {
            return null;
        }

        // 2. 缺少头信息时补上
        if (!text.startsWith("---")) {
            text = "---\nname: " + skill.getName() + "\ndescription: "
                    + AiSkillFileServiceImpl.toFrontmatterValue(skill.getDescription()) + "\n---\n\n" + text;
        }
        return text + "\n";
    }

}
