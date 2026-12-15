package cn.iocoder.yudao.module.ai1.service.session;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionCreateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateModelReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session.AiSessionUpdateMyReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.session.vo.workspace.AiSessionWorkspaceRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.session.AiSessionMapper;
import cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.ai1.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionNoticeStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxWorkspaceBO;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionEventManager;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiA2aUtils;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionWorkspaceUtils;
import cn.iocoder.yudao.module.ai1.util.AiSubAgentUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_SUB_AGENT_READ_ONLY;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_FILE_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_FILE_OPERATE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_PATH_INVALID;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_WORKSPACE_UNAVAILABLE;

/**
 * AI 会话 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiSessionServiceImpl implements AiSessionService {

    // TODO @AI：不限制；
    /**
     * 工作空间一次最多列出的文件与目录数
     */
    static final int WORKSPACE_LIST_MAX_COUNT = 2000;
    // TODO @AI：不限制；
    /**
     * 工作空间一个压缩包最多解压的文件数
     */
    static final int WORKSPACE_UNZIP_MAX_COUNT = 2000;
    // TODO @AI：不限制；
    /**
     * 工作空间一个压缩包解压后的总字节数上限：防止压缩炸弹，不是工作空间的容量上限
     */
    static final long WORKSPACE_UNZIP_MAX_SIZE = 1024L * 1024 * 1024;
    // TODO @AI：不限制；
    /**
     * 等待同一会话的其它上传分配沙箱实例的最长时间，单位：秒
     */
    private static final long WORKSPACE_INITIALIZE_LOCK_WAIT_SECONDS = 60;

    @Resource
    private AiSessionMapper sessionMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private YudaoAiProperties aiProperties;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionMessageService sessionMessageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionStreamRuntime sessionStreamRuntime;
    @Resource
    private AiSessionEventManager sessionEventManager;
    @Resource
    private AiSandboxInstanceService sandboxInstanceService;

    @Resource
    // TODO @AI：是不是有个 redis dao 噢，类似别的模块；
    private RedissonClient redissonClient;

    // ========== 我的 ==========

    @Override
    public Long createSessionMy(Long userId, AiSessionCreateMyReqVO createReqVO) {
        // 1.1 校验 Agent 可用
        agentService.validateAgentUsable(createReqVO.getAgentId(), userId);
        // 1.2 校验模型：需为启用的对话模型
        if (createReqVO.getModelId() != null) {
            modelService.validateChatModel(null, createReqVO.getModelId());
        }

        // 2. 插入：一并保存新会话选择的模型、联网、思考档位；首条消息发送后，标题自动替换为提问内容
        AiSessionDO session = new AiSessionDO().setAgentId(createReqVO.getAgentId())
                .setUserId(userId).setTitle(AiSessionDO.TITLE_DEFAULT).setPinned(false)
                .setModelId(createReqVO.getModelId()).setWebSearch(Boolean.TRUE.equals(createReqVO.getWebSearch()))
                .setReasoningLevel(StrUtil.trimToNull(createReqVO.getReasoningLevel()));
        sessionMapper.insert(session);
        return session.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSessionMy(Long userId, AiSessionUpdateMyReqVO updateReqVO) {
        // 1. 校验归属：子 Agent 会话只读
        validateSessionMyWritable(userId, updateReqVO.getId());

        // 2.1 更新标题、置顶：标题为空时不修改，取消置顶时清空置顶时间
        String title = StrUtil.trimToNull(updateReqVO.getTitle());
        if (title != null || updateReqVO.getPinned() != null) {
            sessionMapper.updateTitleAndPinnedById(updateReqVO.getId(), title, updateReqVO.getPinned());
        }
        // 2.2 更新联网搜索、思考档位：字段为空时不修改，思考档位为空串时清空；不改变会话的活跃时间
        String reasoningLevel = StrUtil.trim(updateReqVO.getReasoningLevel());
        if (updateReqVO.getWebSearch() != null || reasoningLevel != null) {
            sessionMapper.updateWebSearchAndReasoningLevelById(updateReqVO.getId(), updateReqVO.getWebSearch(), reasoningLevel);
        }
    }

    @Override
    public void updateSessionModelMy(Long userId, AiSessionUpdateModelReqVO updateReqVO) {
        // 1.1 校验归属：子 Agent 会话只读
        validateSessionMyWritable(userId, updateReqVO.getId());
        // 1.2 校验模型：需为启用的对话模型
        if (updateReqVO.getModelId() != null) {
            modelService.validateChatModel(null, updateReqVO.getModelId());
        }

        // 2. 显式写入，支持置空；思考档位恢复为模型默认
        sessionMapper.updateModelIdById(updateReqVO.getId(), updateReqVO.getModelId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSessionMy(Long userId, Long id) {
        // 1. 校验归属：子 Agent 会话随上层会话删除，不能单独删除
        validateSessionMyWritable(userId, id);

        // 2.1 收集会话及其全部子 Agent 会话：逐层锁定，之后不会再在已锁定的会话下创建子会话
        List<Long> ids = getSessionTreeIdList(id);
        // 2.2 取消仍在生成的回复：先上层后下层，停止上层时同步子 Agent 随之停止
        sessionMessageService.cancelSessionMessageGeneration(ids);
        // 2.3 删除会话；请求日志保留，用于审计
        sessionMapper.deleteByIds(ids);
        // 2.4 删除会话下的消息
        sessionMessageService.deleteSessionMessageListBySessionIds(ids);
    }

    /**
     * 获得会话及其全部子 Agent 会话的编号：按层广度遍历，每个会话先取得行锁，与 call_agent 创建子会话串行
     *
     * 子会话使用当前读（FOR UPDATE）逐层查询并锁定：MySQL 可重复读下，快照读读不到等锁期间其他事务已提交的子会话
     *
     * 遍历已存在的完整子树，不受最大嵌套深度限制：调低配置前创建的更深子会话也一并删除；已收集的编号不再访问，链路异常成环时也会结束
     */
    private List<Long> getSessionTreeIdList(Long id) {
        // 1. 锁定会话：与发送、call_agent 创建子会话取同一把行锁
        sessionMapper.updateForLockById(id);
        // 2. 逐层锁定子会话，直到没有新的子会话：按编号去重，保持先上层后下层
        Set<Long> ids = new LinkedHashSet<>();
        List<Long> level = Collections.singletonList(id);
        while (CollUtil.isNotEmpty(level)) {
            ids.addAll(level);
            List<AiSessionDO> children = sessionMapper.selectListForUpdate(AiSessionDO::getParentSessionId, level);
            level = convertList(children, AiSessionDO::getId, child -> !ids.contains(child.getId()));
        }
        return new ArrayList<>(ids);
    }

    @Override
    public AiSessionDO validateSessionMy(Long userId, Long id) {
        // 1. 校验会话存在且属于当前用户
        AiSessionDO session = sessionMapper.selectById(id);
        if (session == null || ObjUtil.notEqual(session.getUserId(), userId)) {
            throw exception(SESSION_NOT_EXISTS);
        }
        // 2. 子 Agent 会话：沿父链逐层校验，上层会话须仍然存在且属于同一用户，上层删除后子会话随之不可见；
        // 超过最大嵌套深度仍未到根，说明链路异常，按不存在处理
        AiSessionDO current = session;
        for (int i = 0; current.getParentSessionId() != null; i++) {
            AiSessionDO parent = i <= aiProperties.getSession().getSubAgent().getMaxDepth()
                    ? sessionMapper.selectById(current.getParentSessionId()) : null;
            if (parent == null || ObjUtil.notEqual(parent.getUserId(), userId)) {
                throw exception(SESSION_NOT_EXISTS);
            }
            current = parent;
        }
        return session;
    }

    @Override
    public AiSessionDO validateSessionMyWritable(Long userId, Long id) {
        AiSessionDO session = validateSessionMy(userId, id);
        if (session.getParentSessionId() != null) {
            throw exception(SESSION_SUB_AGENT_READ_ONLY);
        }
        return session;
    }

    @Override
    public List<AiSessionDO> getSessionListByUserId(Long userId, Long agentId) {
        return sessionMapper.selectListByUserId(userId, agentId);
    }

    // ========== 我的：工作空间 ==========

    // TODO @AI：链式调用；
    @Override
    public AiSessionWorkspaceRespVO getSessionWorkspaceMy(Long userId, Long sessionId) {
        // 1. 校验会话属于当前用户
        AiSessionDO session = validateSessionMy(userId, sessionId);
        AiAgentDO agent = agentService.getAgent(session.getAgentId());
        AiSessionWorkspaceRespVO respVO = new AiSessionWorkspaceRespVO().setAvailable(false).setTruncated(false)
                .setWritable(isWorkspaceWritable(session, agent)).setFiles(new ArrayList<>());

        // 2. 会话的工作目录：还没有使用过沙箱时没有，不创建
        AiSandboxWorkspaceBO workspace;
        try {
            workspace = sandboxInstanceService.getSessionWorkspace(session, agent, false);
        } catch (ServiceException e) {
            return respVO.setWritable(false).setReason(e.getMessage());
        }
        if (workspace == null) {
            return respVO.setReason(respVO.getWritable() ? null : "智能体没有开启代码沙箱");
        }

        // 3. 列出文件与目录
        respVO.setAvailable(true).setBackendType(workspace.getBackendType()).setWorkingDirectory(workspace.getWorkingDirectory());
        respVO.setTruncated(AiSessionWorkspaceUtils.listFiles(workspace.getSessionWorkspacePath(), WORKSPACE_LIST_MAX_COUNT, respVO.getFiles()));
        return respVO;
    }

    @Override
    public void uploadSessionWorkspaceFileMy(Long userId, Long sessionId, String directory, MultipartFile file, boolean unzip) {
        // 1.1 校验会话属于当前用户，且可写
        AiSessionDO session = validateSessionMyWritable(userId, sessionId);
        // 1.2 校验文件名
        String name = AiSessionWorkspaceUtils.validateFileName(file.getOriginalFilename());

        // 2. 会话的工作目录：还没有使用过沙箱时分配实例
        AiSandboxWorkspaceBO workspace = getWorkspaceForWrite(session);
        Path root = workspace.getSessionWorkspacePath();
        // Docker：新建的目录、文件交给容器用户，沙箱里的命令可以改写
        Consumer<Path> onCreate = AiSandboxBackendTypeEnum.isDocker(workspace.getBackendType())
                ? sandboxInstanceService::grantSandboxWorkspacePath : null;
        Path targetDirectory = AiSessionWorkspaceUtils.resolveDirectory(root, directory);
        AiSessionWorkspaceUtils.createDirectories(root, targetDirectory, onCreate);

        // 3.1 解压：先存成临时文件再读取，解压完删除
        if (unzip) {
            Path tempFile = null;
            try {
                tempFile = Files.createTempFile("ai1-workspace-", ".zip");
                try (InputStream in = file.getInputStream()) {
                    Files.copy(in, tempFile, StandardCopyOption.REPLACE_EXISTING);
                }
                AiSessionWorkspaceUtils.unzip(root, targetDirectory, tempFile, WORKSPACE_UNZIP_MAX_COUNT, WORKSPACE_UNZIP_MAX_SIZE, onCreate);
            } catch (IOException e) {
                log.warn("[uploadSessionWorkspaceFileMy][会话({}) 压缩包({}) 保存失败]", sessionId, name, e);
                throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "保存压缩包失败");
            } finally {
                deleteTempFile(tempFile);
            }
            return;
        }
        // 3.2 保存文件：同名文件覆盖
        Path target = AiSessionWorkspaceUtils.resolvePath(root,
                AiSessionWorkspaceUtils.getRelativePath(root, targetDirectory.resolve(name)));
        try (InputStream in = file.getInputStream()) {
            AiSessionWorkspaceUtils.writeFile(root, target, in, Long.MAX_VALUE, onCreate);
        } catch (IOException e) {
            log.warn("[uploadSessionWorkspaceFileMy][会话({}) 文件({}) 读取失败]", sessionId, name, e);
            throw exception(SESSION_WORKSPACE_FILE_OPERATE_FAIL, "读取上传的文件失败");
        }
    }

    @Override
    public void deleteSessionWorkspaceFileListMy(Long userId, Long sessionId, List<String> paths) {
        if (CollUtil.isEmpty(paths)) {
            throw exception(SESSION_WORKSPACE_PATH_INVALID, "请选择要删除的文件");
        }
        // 1. 校验会话属于当前用户，且可写；工作目录须已存在
        AiSessionDO session = validateSessionMyWritable(userId, sessionId);
        Path root = getWorkspaceForRead(session).getSessionWorkspacePath();
        // 2. 先全部解析，再删除：有一个路径不正确时都不删
        List<Path> targets = new ArrayList<>(paths.size());
        paths.forEach(path -> targets.add(AiSessionWorkspaceUtils.resolvePath(root, path)));
        targets.forEach(AiSessionWorkspaceUtils::delete);
    }

    @Override
    public void clearSessionWorkspaceMy(Long userId, Long sessionId) {
        // 1. 校验会话属于当前用户，且可写；工作目录须已存在
        AiSessionDO session = validateSessionMyWritable(userId, sessionId);
        Path root = getWorkspaceForRead(session).getSessionWorkspacePath();
        // 2. 清空
        AiSessionWorkspaceUtils.clear(root);
    }

    @Override
    public Path getSessionWorkspaceFileMy(Long userId, Long sessionId, String path) {
        // 1. 校验会话属于当前用户；工作目录须已存在
        AiSessionDO session = validateSessionMy(userId, sessionId);
        Path root = getWorkspaceForRead(session).getSessionWorkspacePath();
        // 2. 须是会话目录内的普通文件
        Path target = AiSessionWorkspaceUtils.resolvePath(root, path);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw exception(SESSION_WORKSPACE_FILE_NOT_EXISTS);
        }
        return target;
    }

    @Override
    public void writeSessionWorkspaceZipMy(Long userId, Long sessionId, List<String> paths, OutputStream out) throws IOException {
        // 1. 校验会话属于当前用户；工作目录须已存在
        AiSessionDO session = validateSessionMy(userId, sessionId);
        Path root = getWorkspaceForRead(session).getSessionWorkspacePath();
        // 2. 解析路径后打包；为空表示全部
        List<Path> targets = new ArrayList<>();
        CollUtil.emptyIfNull(paths).forEach(path -> targets.add(AiSessionWorkspaceUtils.resolvePath(root, path)));
        AiSessionWorkspaceUtils.zip(root, targets, out);
    }

    /**
     * 工作空间是否可以上传：不是子 Agent 的会话，且会话已有沙箱实例、或智能体开启了代码沙箱
     */
    private static boolean isWorkspaceWritable(AiSessionDO session, AiAgentDO agent) {
        return session.getParentSessionId() == null
                && (session.getSandboxInstanceId() != null || (agent != null && agent.getSandboxConfigId() != null));
    }

    /**
     * 获得会话已有的工作目录：没有时抛出异常
     */
    private AiSandboxWorkspaceBO getWorkspaceForRead(AiSessionDO session) {
        AiSandboxWorkspaceBO workspace = sandboxInstanceService.getSessionWorkspace(session,
                agentService.getAgent(session.getAgentId()), false);
        if (workspace == null) {
            throw exception(SESSION_WORKSPACE_UNAVAILABLE, "会话还没有工作目录");
        }
        return workspace;
    }

    /**
     * 获得会话的工作目录，没有时创建：会话还没有使用过沙箱时，按智能体的沙箱配置分配实例
     *
     * 分配实例要求同一会话串行：多个文件并发上传时用会话级的锁串行，持锁后重读会话；
     * 回复生成中时生成链路自己会分配，这里不抢着分配，提示稍后再试
     */
    private AiSandboxWorkspaceBO getWorkspaceForWrite(AiSessionDO session) {
        AiAgentDO agent = agentService.getAgent(session.getAgentId());
        // 1. 已有工作目录：直接使用
        AiSandboxWorkspaceBO workspace = sandboxInstanceService.getSessionWorkspace(session, agent, false);
        if (workspace != null) {
            return workspace;
        }
        // 2. 没有：加锁后创建
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_WORKSPACE_INITIALIZE_LOCK, session.getId()));
        boolean locked;
        try {
            locked = lock.tryLock(WORKSPACE_INITIALIZE_LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            locked = false;
        }
        if (!locked) {
            throw exception(SESSION_WORKSPACE_UNAVAILABLE, "工作目录正在准备，请稍后重试");
        }
        try {
            AiSessionDO latest = getSession(session.getId());
            if (latest.getSandboxInstanceId() == null
                    && CollUtil.isNotEmpty(sessionMessageService.getGeneratingAssistantMessageIdList(session.getId()))) {
                throw exception(SESSION_WORKSPACE_UNAVAILABLE, "回复生成中，工作目录正在准备，请稍后重试");
            }
            return sandboxInstanceService.getSessionWorkspace(latest, agent, true);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 删除上传时落盘的临时文件；失败只记日志
     */
    // TODO @AI：是不是使用 hutool 的工具方法？
    // TODO @AI：这个是不是全局可以封装一个方法。
    private static void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            log.warn("[deleteTempFile][临时文件({}) 删除失败]", tempFile, e);
        }
    }

    // ========== 查询 ==========

    @Override
    public AiSessionDO getSession(Long id) {
        return sessionMapper.selectById(id);
    }

    @Override
    public List<AiSessionDO> getSessionList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return sessionMapper.selectByIds(ids);
    }

    @Override
    public PageResult<AiSessionDO> getSessionPage(AiSessionPageReqVO pageReqVO) {
        return sessionMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiSessionDO> getSessionListByAgentIdAndUserId(Long agentId, Long userId) {
        return sessionMapper.selectListByAgentIdAndUserId(agentId, userId);
    }

    @Override
    public List<Long> getUserIdListByAgentId(Long agentId) {
        return sessionMapper.selectUserIdListByAgentId(agentId);
    }

    // ========== 内部：消息落库、长期记忆归档使用 ==========

    @Override
    public void updateSessionTitle(Long id, String title) {
        sessionMapper.updateById(new AiSessionDO().setId(id).setTitle(title));
    }

    @Override
    public void touchSession(Long id) {
        AiSessionDO updateObj = new AiSessionDO().setId(id);
        updateObj.setUpdateTime(LocalDateTime.now());
        sessionMapper.updateById(updateObj);
    }

    @Override
    public boolean lockSession(Long id) {
        return sessionMapper.updateForLockById(id) > 0;
    }

    // ========== 子 Agent：链路 ==========

    @Override
    public AiSessionSubAgentChainBO getSubAgentChain(AiSessionDO session) {
        // 沿父会话逐层向上；超出最大深度仍未到根，说明链路异常，按已达上限处理（不再提供 call_agent）
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        int depth = 0;
        AiSessionDO current = session;
        while (current.getParentSessionId() != null && depth <= maxDepth) {
            AiSessionDO parent = sessionMapper.selectById(current.getParentSessionId());
            if (parent == null) {
                break;
            }
            current = parent;
            depth++;
        }
        return new AiSessionSubAgentChainBO().setDepth(current.getParentSessionId() == null ? depth : maxDepth)
                .setRootSessionId(current.getId());
    }

    // ========== 子 Agent：创建 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiSessionMessageDO createSubAgentSession(AiToolContext parent, String toolCallId, AiAgentDO agent,
                                                    String description, String prompt, boolean background) {
        // 1.1 锁定父会话：与删除会话取同一把行锁，已删除时放弃
        if (!lockSession(parent.getSessionId())) {
            throw new IllegalStateException("上层会话已删除");
        }
        // 1.2 锁定发起调用的 assistant 消息，并确认仍在生成中：已停止、结束的回复不再创建子会话。加锁顺序为「会话 → 消息」，与删除会话一致
        if (sessionMessageService.lockGeneratingAssistantMessage(parent.getMessageId(), parent.getSessionId()) == null) {
            throw new IllegalStateException("上层回复已结束");
        }
        // 1.3 子 Agent 的默认模型：需开启且为对话模型；远端 A2A 的 Agent 没有本地模型
        boolean a2a = AiAgentModeEnum.isA2a(agent.getAgentMode());
        AiModelDO model = a2a ? null : modelService.validateChatModel(agent.getProviderId(), agent.getModelId());

        // 2. 子会话：只读，属于同一用户；后台执行时等待通知，同步执行的结果就是原工具结果
        AiSessionDO session = new AiSessionDO().setAgentId(agent.getId()).setUserId(parent.getUserId())
                .setTitle(StrUtil.maxLength(StrUtil.cleanBlank(description), AiSessionDO.TITLE_MAX_LENGTH - 3))
                .setPinned(false).setWebSearch(parent.isWebSearch() && Boolean.TRUE.equals(agent.getWebSearchEnabled()))
                .setParentSessionId(parent.getSessionId()).setParentMessageId(parent.getMessageId())
                .setParentToolCallId(toolCallId)
                .setNoticeStatus(background ? AiSessionNoticeStatusEnum.PENDING.getStatus() : null);
        sessionMapper.insert(session);

        // 3. 提问（本轮设置的快照）+ assistant 占位：与普通会话一致，生成、续传、停止都按 assistant 消息编号
        sessionMessageService.createSessionMessage(new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setParts(AiSessionUtils.buildTextParts(prompt))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setModelId(a2a ? null : model.getId()).setModel(a2a ? AiA2aUtils.getModelName(agent) : model.getModel())
                .setWebSearch(session.getWebSearch()));
        AiSessionMessageDO assistantMessage = new AiSessionMessageDO().setSessionId(session.getId())
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        sessionMessageService.createSessionMessage(assistantMessage);
        return assistantMessage;
    }

    // ========== 子 Agent：通知 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AiSessionMessageDO.Notice> consumeSubAgentNoticeList(Long sessionId, Long messageId) {
        // 1.1 快速判断：没有待通知的后台子会话时不加锁
        if (CollUtil.isEmpty(sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus()))) {
            return Collections.emptyList();
        }
        // 1.2 锁定会话、再锁定读取通知的 assistant 消息，加锁顺序与创建子会话、删除会话一致：
        // 与回填终态串行，回复已结束时不再读取，结果保留到之后的轮次
        if (!lockSession(sessionId)) {
            return Collections.emptyList();
        }
        AiSessionMessageDO message = sessionMessageService.lockGeneratingAssistantMessage(messageId, sessionId);
        if (message == null) {
            return Collections.emptyList();
        }
        // 1.3 锁内重新查询待通知的后台子会话，及其 assistant 消息
        List<AiSessionDO> children = sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus());
        if (CollUtil.isEmpty(children)) {
            return Collections.emptyList();
        }
        Map<Long, AiSessionMessageDO> messageMap = convertMap(sessionMessageService.getAssistantMessageListBySessionIds(
                convertSet(children, AiSessionDO::getId)), AiSessionMessageDO::getSessionId);
        Map<Long, AiAgentDO> agentMap = agentService.getAgentMap(convertSet(children, AiSessionDO::getAgentId));

        // 2. 只读取已结束的：按条件更新为已通知，并发读取时只有一方更新成功
        int maxLength = aiProperties.getSession().getSubAgent().getResultMaxLength();
        List<AiSessionMessageDO.Notice> notices = new ArrayList<>();
        for (AiSessionDO child : children) {
            AiSessionMessageDO childMessage = messageMap.get(child.getId());
            if (childMessage == null || AiSessionMessageStatusEnum.isGenerating(childMessage.getStatus())) {
                continue;
            }
            if (sessionMapper.updateNoticeStatusByIdAndNoticeStatus(child.getId(), AiSessionNoticeStatusEnum.PENDING.getStatus(),
                    AiSessionNoticeStatusEnum.NOTIFIED.getStatus()) == 0) {
                continue;
            }
            AiAgentDO agent = agentMap.get(child.getAgentId());
            notices.add(new AiSessionMessageDO.Notice().setSessionId(child.getId()).setMessageId(childMessage.getId())
                    .setToolCallId(child.getParentToolCallId()).setAgentId(child.getAgentId())
                    .setAgentName(agent != null ? agent.getName() : null).setDescription(child.getTitle())
                    .setStatus(childMessage.getStatus()).setText(AiSubAgentUtils.buildResultText(childMessage, maxLength)));
        }
        if (notices.isEmpty()) {
            return notices;
        }

        // 3. 通知与「已通知」同一事务落到 assistant 消息的分块，作为已读取的凭据：之后结果流写入失败、执行权失效时，
        // 回填与中断收尾按分块编号合入，不会丢失；原工具结果不改动
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(CollUtil.emptyIfNull(message.getParts()));
        notices.forEach(notice -> parts.add(AiSubAgentUtils.buildNoticePart(notice)));
        sessionMessageService.updateGeneratingAssistantMessageParts(messageId, parts);
        return notices;
    }

    // ========== 子 Agent：自动续轮 ==========

    @Override
    public void handleAssistantMessageFinished(Long messageId) {
        Runnable task = () -> {
            // 1. 自动续轮
            AiSessionMessageDO message = null;
            AiSessionDO session = null;
            try {
                message = sessionMessageService.getSessionMessage(messageId);
                session = getAssistantMessageSession(message);
                if (session != null) {
                    wake(session);
                }
            } catch (Exception e) {
                log.warn("[handleAssistantMessageFinished][助手消息({}) 结束后的子 Agent 处理失败]", messageId, e);
            }
            // 2. 子会话的回复结束：向根会话跟随中的连接下发子 Agent 结束（更新卡片、打开着的子会话抽屉），并触发复查；
            // 放在续轮之后，复查时能读到新建的续轮占位。只是给界面的，沿父链送到根会话（界面只跟随根会话）；
            // 交给模型的结果通知与续轮仍只到直接上层，不越级
            if (session != null && session.getParentSessionId() != null) {
                try {
                    sessionEventManager.publishSubAgent(getSubAgentChain(session).getRootSessionId(),
                            buildSubAgentEvent(session, message));
                } catch (Exception e) {
                    log.warn("[handleAssistantMessageFinished][助手消息({}) 子 Agent 结束通知失败]", messageId, e);
                }
            }
        };
        // 在事务内（例如删除会话时停止）：提交之后再处理，删除已生效时不会再续轮
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    task.run();
                }

            });
            return;
        }
        task.run();
    }

    @Override
    public void wakeAfterMessageFinished(Long messageId) {
        AiSessionDO session = getAssistantMessageSession(messageId);
        if (session != null) {
            wake(session);
        }
    }

    /**
     * 获得 assistant 消息所在的会话
     *
     * @return 会话；消息不存在、不是 assistant 消息、会话已删除时为 null
     */
    private AiSessionDO getAssistantMessageSession(Long messageId) {
        return getAssistantMessageSession(sessionMessageService.getSessionMessage(messageId));
    }

    /**
     * 获得 assistant 消息所在的会话
     *
     * @param message 消息
     * @return 会话；消息为空、不是 assistant 消息、会话已删除时为 null
     */
    private AiSessionDO getAssistantMessageSession(AiSessionMessageDO message) {
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            return null;
        }
        return sessionMapper.selectById(message.getSessionId());
    }

    /**
     * 构建 subagent_done 事件的 data：只含界面用到的字段，即子会话（定位根会话里的卡片）与它 assistant 消息的终态、Token
     */
    private static Map<String, Object> buildSubAgentEvent(AiSessionDO session, AiSessionMessageDO message) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("sessionId", session.getId());
        event.put("status", message.getStatus());
        event.put("totalTokens", message.getTotalTokens());
        return event;
    }

    /**
     * 会话的回复结束后检查自动续轮
     *
     * @param session 回复所在的会话
     */
    private void wake(AiSessionDO session) {
        // 1. 根会话的回复结束：检查自身是否有已结束的后台结果
        if (session.getParentSessionId() == null) {
            tryWake(session);
            return;
        }
        // 2. 后台子 Agent 结束：只有父会话是根会话时才可能续轮；中间层已结束时不重开，结果留在它的子树里
        if (!AiSessionNoticeStatusEnum.isPending(session.getNoticeStatus())) {
            return;
        }
        AiSessionDO parent = sessionMapper.selectById(session.getParentSessionId());
        if (parent != null && parent.getParentSessionId() == null) {
            tryWake(parent);
        }
    }

    /**
     * 根会话空闲时自动续轮：创建只有模型输入的一轮，由它读取已结束的后台结果；不伪造用户消息
     *
     * 占位在独立事务中创建并提交后才投递：本方法可能在其他事务的提交回调中执行，此时仍绑定着已提交的连接，
     * 加入它的写入不会再提交，worker 会读不到占位。
     *
     * 投递失败（含超时等结果不确定）时不改占位，直接抛出：同一编号此前可能已入队、正在执行，按失败收尾会丢掉它的回复。
     * 占位保持生成中，由调用方保留任务记录，之后接管时按同一编号重新投递；执行锁与结果流保证只生成一次
     */
    private void tryWake(AiSessionDO session) {
        // 1. 快速判断：没有已结束、待通知的后台结果时不加锁
        if (!hasFinishedPendingChild(session.getId())) {
            return;
        }
        // 2. 独立事务内校验并创建续轮占位（或取得已提交、尚未投递的续轮）
        Long messageId = getSelf().createWakeRound(session.getId());
        if (messageId == null) {
            return;
        }
        // 3. 提交之后投递；失败时原样抛出，占位保持生成中
        sessionStreamRuntime.submitModelOnly(messageId, session.getAgentId(), session.getId());
        // 4. 通知跟随中的连接复查：占位已提交，同一连接转发这条新的回复；确认任务前补建、补投的续轮同样经由这里
        sessionEventManager.publish(session.getId());
    }

    /**
     * 创建续轮占位：锁定会话后校验
     *
     * 1. 没有生成中的回复：忙碌时由当前回复在工具调用之间读取。
     *    例外是已提交、但投递前进程退出的自动续轮（仍在生成中、结果流不存在）：返回它，由调用方按同一编号重新投递，
     *    执行锁与结果流保证只生成一次；本轮回复、回答提问后的续接不在此列
     * 2. 最后一条回复不是仍可回答的提问（成功结束、尚未回答）：等待回答时只保存结果，回答后的续接先接上原工具结果，再读取；
     *    已失败、已停止的回复不能再回答，不阻塞续轮
     * 3. 自上一条用户消息起的自动续轮次数不超过上限：只是调度保护，防止续轮反复触发，结果保留到下一轮；
     *    只计自动续轮，本轮回复、回答提问后的续接不计
     * 4. 锁内仍有已结束、待通知的后台结果
     *
     * 使用独立事务：提交后同库的新连接即可读到占位，再由调用方投递。经由代理调用（{@link #getSelf()}），事务才生效
     *
     * @return 续轮占位的 assistant 消息编号；不满足时返回 null
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Long createWakeRound(Long sessionId) {
        // 1.1 锁定会话：与发送、回答、删除串行；已删除时放弃
        if (!lockSession(sessionId)) {
            return null;
        }
        // 1.2 自上一条用户消息起的回复
        AiSessionMessageDO lastUser = sessionMessageService.getLastUserSessionMessage(sessionId, Long.MAX_VALUE);
        if (lastUser == null) {
            return null;
        }
        List<AiSessionMessageDO> replies = sessionMessageService.getNormalSessionMessageList(sessionId,
                lastUser.getId(), Long.MAX_VALUE);
        AiSessionMessageDO last = CollUtil.getLast(replies);
        if (last == null) {
            return null;
        }
        // 1.3 有生成中的回复：只有它是尚未投递的自动续轮时，返回它重新投递
        List<Long> generatingIds = sessionMessageService.getGeneratingAssistantMessageIdList(sessionId);
        if (CollUtil.isNotEmpty(generatingIds)) {
            boolean unsubmitted = generatingIds.size() == 1 && last.getId().equals(generatingIds.get(0))
                    && isWakeRound(replies, replies.size() - 1)
                    && !sessionStreamRuntime.isResultStreamExists(last.getId());
            return unsubmitted ? last.getId() : null;
        }
        // 1.4 最后一条回复是仍可回答的提问，或自动续轮次数已达上限
        if (isWakeBlocked(replies)) {
            return null;
        }
        // 1.5 锁内重新确认有已结束、待通知的后台结果
        if (!hasFinishedPendingChild(sessionId)) {
            return null;
        }

        // 2. 续轮占位：与普通回复一致，跟随中的连接按上次转发的助手消息找到其后的这一条并转发
        touchSession(sessionId);
        AiSessionMessageDO message = new AiSessionMessageDO().setSessionId(sessionId)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setParts(new ArrayList<>())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        return sessionMessageService.createSessionMessage(message);
    }

    /**
     * 判断自动续轮是否被阻塞：最后一条回复是仍可回答的提问（成功结束、尚未回答），或自动续轮次数已达上限
     *
     * @param replies 上一条用户消息之后的回复，按编号升序，不为空
     * @return 是否被阻塞
     */
    private boolean isWakeBlocked(List<AiSessionMessageDO> replies) {
        AiSessionMessageDO last = CollUtil.getLast(replies);
        AiSessionMessageDO.Ask ask = AiAskQuestionUtils.getAsk(last.getParts());
        if (ask != null && !AiAskQuestionUtils.isAnswered(ask)
                && AiSessionMessageStatusEnum.isSuccess(last.getStatus())) {
            return true;
        }
        return countWakeRounds(replies) >= aiProperties.getSession().getSubAgent().getMaxConsecutiveWakes();
    }

    /**
     * 统计自动续轮的次数
     *
     * @param replies 上一条用户消息之后的回复，按编号升序
     * @return 自动续轮的次数
     */
    private static int countWakeRounds(List<AiSessionMessageDO> replies) {
        int count = 0;
        for (int i = 0; i < replies.size(); i++) {
            if (isWakeRound(replies, i)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断回复是否为自动续轮：上一条用户消息之后的第一条是本轮回复，前一条回复的提问记录的续接占位是回答后的续接，其余都是自动续轮
     *
     * @param replies 上一条用户消息之后的回复，按编号升序
     * @param index   回复的下标
     * @return 是否为自动续轮
     */
    private static boolean isWakeRound(List<AiSessionMessageDO> replies, int index) {
        if (index <= 0) {
            return false;
        }
        AiSessionMessageDO.Ask previousAsk = AiAskQuestionUtils.getAsk(replies.get(index - 1).getParts());
        return previousAsk == null || ObjUtil.notEqual(previousAsk.getContinuationMessageId(), replies.get(index).getId());
    }

    /**
     * 判断会话是否有已结束、但完成通知仍待处理的子会话
     *
     * @param sessionId 父会话编号
     * @return 是否存在通知待处理、且 assistant 消息已不在生成中的子会话
     */
    private boolean hasFinishedPendingChild(Long sessionId) {
        List<AiSessionDO> children = sessionMapper.selectListByParentSessionIdAndNoticeStatus(sessionId,
                AiSessionNoticeStatusEnum.PENDING.getStatus());
        if (CollUtil.isEmpty(children)) {
            return false;
        }
        return CollUtil.anyMatch(sessionMessageService.getAssistantMessageListBySessionIds(convertSet(children, AiSessionDO::getId)),
                message -> !AiSessionMessageStatusEnum.isGenerating(message.getStatus()));
    }

    // ========== 子 Agent：跟随 ==========

    @Override
    public boolean hasPendingSubAgent(Long sessionId) {
        // 1. 子树里仍有生成中的子 Agent：逐层向下，不超过最大嵌套深度
        int maxDepth = aiProperties.getSession().getSubAgent().getMaxDepth();
        Collection<Long> parentIds = Collections.singleton(sessionId);
        for (int depth = 0; depth < maxDepth; depth++) {
            Set<Long> childIds = convertSet(sessionMapper.selectList(AiSessionDO::getParentSessionId, parentIds),
                    AiSessionDO::getId);
            if (childIds.isEmpty()) {
                break;
            }
            if (sessionMessageService.getMaxSessionMessageId(childIds, AiSessionMessageStatusEnum.GENERATING.getStatus()) != null) {
                return true;
            }
            parentIds = childIds;
        }
        // 2. 有已结束、待通知的后台结果，且仍可自动续轮：续轮占位还没有创建（例如正在子 Agent 终态提交后的回调里）。
        // 等待回答提问、续轮次数已达上限时不会再续轮，结果保留到下一轮，不再等待
        if (!hasFinishedPendingChild(sessionId)) {
            return false;
        }
        AiSessionMessageDO lastUser = sessionMessageService.getLastUserSessionMessage(sessionId, Long.MAX_VALUE);
        if (lastUser == null) {
            return false;
        }
        List<AiSessionMessageDO> replies = sessionMessageService.getNormalSessionMessageList(sessionId,
                lastUser.getId(), Long.MAX_VALUE);
        return !replies.isEmpty() && !isWakeBlocked(replies);
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     */
    private AiSessionServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
