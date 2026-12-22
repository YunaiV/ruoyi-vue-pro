package cn.iocoder.yudao.module.ai.service.hook;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.controller.admin.hook.vo.AiHookPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.hook.vo.AiHookSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.hook.AiHookDO;
import cn.iocoder.yudao.module.ai.dal.mysql.hook.AiHookMapper;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.script.groovy.AiGroovyScriptExecutor;
import cn.iocoder.yudao.module.ai.framework.ai.core.script.AiScriptExecutor;
import cn.iocoder.yudao.module.ai.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI Hook Service 实现类
 *
 * 1. 内置 Hook：类型为 {@link AiScriptTypeEnum#BEAN}，实现 {@link AiAgentHook} 的 Spring Bean。表是按租户隔离的，所以不在启动时同步，
 *    而是在查询分页、可选列表时把当前租户缺少的内置 Hook 补进表里；只能开启、停用
 * 2. 自定义 Hook：类型为 {@link AiScriptTypeEnum#GROOVY}，一个实现 {@link AiAgentHook} 的 Groovy 脚本，与自定义工具共用 {@link AiGroovyScriptExecutor}，
 *    与宿主同一个 JVM、没有隔离；需要平台开启 yudao.ai.custom-tool.groovy-enabled
 * 3. 执行：每个 Hook 的每次调用都在 {@link AiScriptExecutor} 的执行线程里进行，沿用自定义工具的超时时间；其它类型拒绝加载
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiHookServiceImpl implements AiHookService {

    @Resource
    private AiHookMapper hookMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;

    @Resource
    private AiScriptExecutor scriptExecutor;
    @Resource
    private AiGroovyScriptExecutor groovyScriptExecutor;

    /**
     * 内置 Hook：没有时为空
     */
    @Autowired(required = false)
    private List<AiAgentHook> builtinHooks = Collections.emptyList();

    @Override
    public Long createHook(AiHookSaveReqVO createReqVO) {
        // 1.1 校验平台已开启 Groovy 脚本
        groovyScriptExecutor.validateEnabled();
        // 1.2 校验名称唯一
        AiHookDO hook = buildCustomHook(createReqVO).setId(null);
        validateHookNameUnique(null, hook.getName());
        // 1.3 校验脚本可编译，并实现 AiAgentHook
        validateScript(hook.getScriptCode());

        // 2. 插入
        hookMapper.insert(hook);
        return hook.getId();
    }

    @Override
    public void updateHook(AiHookSaveReqVO updateReqVO) {
        // 1.1 校验存在：内置 Hook 由系统同步，不能修改
        validateCustomHookExists(updateReqVO.getId());
        // 1.2 校验平台已开启 Groovy 脚本
        groovyScriptExecutor.validateEnabled();
        // 1.3 校验名称唯一
        AiHookDO updateObj = buildCustomHook(updateReqVO);
        validateHookNameUnique(updateReqVO.getId(), updateObj.getName());
        // 1.4 校验脚本可编译，并实现 AiAgentHook
        validateScript(updateObj.getScriptCode());

        // 2. 更新：说明显式写入，允许置空
        hookMapper.updateForSave(updateObj);
    }

    @Override
    public void updateHookStatus(Long id, Integer status) {
        // 1. 校验
        validateHookExists(id);

        // 2. 更新状态
        hookMapper.updateById(new AiHookDO().setId(id).setStatus(status));
    }

    @Override
    public void deleteHook(Long id) {
        // 1. 校验：内置 Hook 不能删除；仍被 Agent 选用时禁止删除。删除不执行脚本，平台关闭 Groovy 后也允许删除
        validateCustomHookExists(id);
        if (agentService.getAgentCountByHookIds(Collections.singleton(id)) > 0) {
            throw exception(HOOK_USED_BY_AGENT);
        }

        // 2. 删除
        hookMapper.deleteById(id);
    }

    /**
     * 校验 Hook 存在
     *
     * @param id Hook 编号
     * @return Hook
     */
    @VisibleForTesting
    AiHookDO validateHookExists(Long id) {
        AiHookDO hook = id != null ? hookMapper.selectById(id) : null;
        if (hook == null) {
            throw exception(HOOK_NOT_EXISTS);
        }
        return hook;
    }

    /**
     * 校验 Hook 存在且是自定义 Hook；内置 Hook 只读
     *
     * @param id Hook 编号
     */
    @VisibleForTesting
    void validateCustomHookExists(Long id) {
        AiHookDO hook = validateHookExists(id);
        if (AiScriptTypeEnum.isBean(hook.getType())) {
            throw exception(HOOK_BUILTIN_READ_ONLY);
        }
    }

    /**
     * 校验 Hook 名称唯一：内置 Hook 在查询时才补进表里，所以还要对比内置 Hook 的类简单名，避免自定义 Hook 抢先占用；
     * Hook 链按名称组装，同名会互相覆盖
     *
     * @param id   Hook 编号；新建时为空
     * @param name Hook 名称
     */
    @VisibleForTesting
    void validateHookNameUnique(Long id, String name) {
        if (anyMatch(builtinHooks, builtinHook -> AopUtils.getTargetClass(builtinHook).getSimpleName().equals(name))) {
            throw exception(HOOK_NAME_DUPLICATE, name);
        }
        AiHookDO hook = hookMapper.selectByName(name);
        if (hook != null && ObjUtil.notEqual(hook.getId(), id)) {
            throw exception(HOOK_NAME_DUPLICATE, name);
        }
    }

    /**
     * 校验 Groovy 脚本：可以编译，并且类实现了 {@link AiAgentHook}
     */
    @VisibleForTesting
    void validateScript(String scriptCode) {
        Class<?> clazz = groovyScriptExecutor.compile(scriptCode);
        if (!AiAgentHook.class.isAssignableFrom(clazz)) {
            throw exception(HOOK_SCRIPT_INVALID);
        }
    }

    /**
     * 把保存请求转换成自定义 Hook：类型固定为 Groovy，名称去掉首尾空白，描述为空白时置空
     *
     * @param reqVO 保存请求
     * @return 自定义 Hook
     */
    private static AiHookDO buildCustomHook(AiHookSaveReqVO reqVO) {
        return new AiHookDO().setId(reqVO.getId()).setName(reqVO.getName().trim())
                .setType(AiScriptTypeEnum.GROOVY.getType()).setDescription(StrUtil.trimToNull(reqVO.getDescription()))
                .setScriptCode(reqVO.getScriptCode()).setStatus(reqVO.getStatus());
    }

    @Override
    public AiHookDO getHook(Long id) {
        return hookMapper.selectById(id);
    }

    @Override
    public PageResult<AiHookDO> getHookPage(AiHookPageReqVO pageReqVO) {
        syncBuiltinHooks();
        return hookMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AiHookDO> getEnabledHookList() {
        syncBuiltinHooks();
        return hookMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    /**
     * 把当前租户缺少的内置 Hook 补进表里：按类全名判断是否已存在；新补的默认开启，已存在的不改动（保留管理员的开启、停用）
     */
    private synchronized void syncBuiltinHooks() {
        if (CollUtil.isEmpty(builtinHooks)) {
            return;
        }
        Set<String> classNames = convertSet(hookMapper.selectListByType(AiScriptTypeEnum.BEAN.getType()), AiHookDO::getClassName);
        for (AiAgentHook builtinHook : builtinHooks) {
            Class<?> clazz = AopUtils.getTargetClass(builtinHook);
            if (classNames.contains(clazz.getName())) {
                continue;
            }
            hookMapper.insert(new AiHookDO().setName(clazz.getSimpleName()).setType(AiScriptTypeEnum.BEAN.getType())
                    .setDescription(builtinHook.getDescription()).setClassName(clazz.getName())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        }
    }

    @Override
    public void validateHookListUsable(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        Map<Long, AiHookDO> hookMap = convertMap(hookMapper.selectByIds(ids), AiHookDO::getId);
        for (Long id : ids) {
            AiHookDO hook = hookMap.get(id);
            if (hook == null || CommonStatusEnum.isDisable(hook.getStatus())) {
                throw exception(HOOK_NOT_USABLE, hook != null ? hook.getName() : id);
            }
        }
    }

    // ========== 运行时 ==========

    @Override
    public AiAgentHookChain buildAgentHookChain(AiAgentDO agent, Long userId, Long sessionId, Long messageId) {
        // 1. Agent 没有选用 Hook
        if (agent == null || CollUtil.isEmpty(agent.getHookIds())) {
            return AiAgentHookChain.EMPTY;
        }
        // 2. 按选择顺序加载：不存在、已停用、加载失败的跳过
        Map<Long, AiHookDO> hookMap = convertMap(hookMapper.selectByIds(agent.getHookIds()), AiHookDO::getId);
        Map<String, AiAgentHook> hooks = new LinkedHashMap<>();
        for (Long id : agent.getHookIds()) {
            AiHookDO hook = hookMap.get(id);
            if (hook == null || CommonStatusEnum.isDisable(hook.getStatus())) {
                continue;
            }
            try {
                hooks.put(hook.getName(), loadHook(hook));
            } catch (RuntimeException e) {
                log.warn("[buildAgentHookChain][Agent({}) 的 Hook({}) 加载失败，已跳过，原因({})]", agent.getId(), hook.getName(), e.getMessage());
            }
        }
        if (hooks.isEmpty()) {
            return AiAgentHookChain.EMPTY;
        }
        // 3. 每次调用都在脚本执行线程里进行，超时后中断
        long timeoutMillis = scriptExecutor.getTimeoutMillis();
        return new AiAgentHookChain(hooks, action -> scriptExecutor.invoke(() -> {
            action.run();
            return null;
        }, timeoutMillis), TenantContextHolder.getTenantId(), userId, agent.getId(), sessionId, messageId);
    }

    /**
     * 加载 Hook：内置 Hook 取对应的 Spring Bean；自定义 Hook 编译 Groovy 脚本并创建实例；其它类型拒绝
     */
    private AiAgentHook loadHook(AiHookDO hook) {
        if (AiScriptTypeEnum.isBean(hook.getType())) {
            return builtinHooks.stream()
                    .filter(builtinHook -> AopUtils.getTargetClass(builtinHook).getName().equals(hook.getClassName()))
                    .findFirst().orElseThrow(() -> new IllegalStateException("内置 Hook 的类不存在：" + hook.getClassName()));
        }
        if (!AiScriptTypeEnum.isGroovy(hook.getType())) {
            throw exception(SCRIPT_TYPE_NOT_SUPPORTED, hook.getType());
        }
        Object instance = groovyScriptExecutor.newInstance(hook.getScriptCode());
        if (!(instance instanceof AiAgentHook)) {
            throw exception(HOOK_SCRIPT_INVALID);
        }
        return (AiAgentHook) instance;
    }

}
