package cn.iocoder.yudao.module.ai.service.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai.dal.mysql.tool.AiToolMapper;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.script.AiScriptExecutor;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.tool.custom.AiCustomToolFunction;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 工具 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiToolServiceImpl implements AiToolService {

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private AiToolMapper toolMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;

    @Resource
    private AiScriptExecutor scriptExecutor;

    @Resource
    private ApplicationContext applicationContext;

    @Override
    public AiToolDO getTool(Long id) {
        return toolMapper.selectById(id);
    }

    @Override
    public List<AiToolDO> getToolList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return toolMapper.selectByIds(ids);
    }

    @Override
    public PageResult<AiToolDO> getToolPage(AiToolPageReqVO pageReqVO) {
        return toolMapper.selectPage(pageReqVO);
    }

    @Override
    public List<String> getToolBeanNameList() {
        // 中立的 AiCustomToolFunction 与当前框架的工具 Bean 都可以绑定
        String[] functionNames = applicationContext.getBeanNamesForType(AiCustomToolFunction.class);
        String[] toolNames = applicationContext.getBeanNamesForType(ToolCallback.class);
        Set<String> names = new TreeSet<>(Arrays.asList(functionNames));
        names.addAll(Arrays.asList(toolNames));
        return new ArrayList<>(names);
    }

    // ========== 我的、市场 ==========

    @Override
    public Long createToolMy(AiToolSaveReqVO createReqVO, Long userId) {
        // 1. 校验标识唯一、类型对应的配置
        validateToolCodeUnique(null, createReqVO.getCode());
        AiToolDO tool = buildTool(createReqVO).setId(null).setUserId(userId).setPublicStatus(false);

        // 2. 插入
        toolMapper.insert(tool);
        return tool.getId();
    }

    @Override
    public void updateToolMy(AiToolSaveReqVO updateReqVO, Long userId) {
        // 1.1 校验所有者；公开后仍可编辑
        validateToolEditable(updateReqVO.getId(), userId);
        // 1.2 校验标识唯一、类型对应的配置
        validateToolCodeUnique(updateReqVO.getId(), updateReqVO.getCode());
        AiToolDO updateObj = buildTool(updateReqVO);

        // 2. 更新：切换类型后不再使用的字段，由 updateForSave 主动置空
        toolMapper.updateForSave(updateObj);
    }

    @Override
    public void deleteToolMy(Long id, Long userId) {
        // 1.1 校验所有者
        validateToolEditable(id, userId);
        // 1.2 校验没有被 Agent 使用
        if (agentService.getAgentCountByToolIds(Collections.singleton(id)) > 0) {
            throw exception(TOOL_USED_BY_AGENT);
        }

        // 2. 删除
        toolMapper.deleteById(id);
    }

    @Override
    public AiToolTestRespVO testToolMy(AiToolTestReqVO reqVO, Long userId) {
        // 1. 校验所有者
        AiToolDO tool = validateToolEditable(reqVO.getId(), userId);

        // 2. 执行：失败时返回错误信息，不抛出
        long startTime = System.currentTimeMillis();
        AiToolTestRespVO respVO = new AiToolTestRespVO();
        try {
            respVO.setSuccess(true).setResult(executeTool(tool, reqVO.getArguments()));
        } catch (ServiceException e) {
            respVO.setSuccess(false).setResult(e.getMessage());
        }
        return respVO.setElapsedMs(System.currentTimeMillis() - startTime);
    }

    @Override
    public void updateToolPublicStatus(Long id, Boolean publicStatus) {
        // 1.1 校验存在
        AiToolDO tool = validateToolExists(id);
        // 1.2 校验上架条件：启用；下架不校验
        if (Boolean.TRUE.equals(publicStatus) && !CommonStatusEnum.isEnable(tool.getStatus())) {
            throw exception(TOOL_PUBLIC_CONDITION_NOT_MET);
        }

        // 2. 更新公开状态
        toolMapper.updateById(new AiToolDO().setId(id).setPublicStatus(publicStatus));
    }

    @Override
    public List<AiToolDO> getUsableToolList(Long userId) {
        return toolMapper.selectListByStatusAndOwnerOrPublic(CommonStatusEnum.ENABLE.getStatus(), userId);
    }

    @Override
    public void validateToolListUsable(Collection<Long> ids, Long userId) {
        validateToolList(ids, tool -> isToolUsable(tool, userId));
    }

    @Override
    public void validateToolListPublic(Collection<Long> ids) {
        validateToolList(ids, tool -> AiCommonUtils.isResourcePublic(tool.getStatus(), tool.getPublicStatus()));
    }

    /**
     * 逐个校验工具存在且满足条件；不满足时抛出资源不可用
     */
    @VisibleForTesting
    void validateToolList(Collection<Long> ids, Predicate<AiToolDO> predicate) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<AiToolDO> list = toolMapper.selectByIds(ids);
        for (Long id : ids) {
            AiToolDO tool = CollUtil.findOne(list, item -> ObjUtil.equals(item.getId(), id));
            if (tool == null || !predicate.test(tool)) {
                throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "工具", tool != null ? tool.getName() : id);
            }
        }
    }

    /**
     * 工具是否可被指定用户使用：启用，且属于该用户或已公开
     */
    private static boolean isToolUsable(AiToolDO tool, Long userId) {
        return AiCommonUtils.isResourceUsable(tool.getStatus(), tool.getPublicStatus(), tool.getUserId(), userId);
    }

    /**
     * 校验工具存在
     */
    @VisibleForTesting
    AiToolDO validateToolExists(Long id) {
        AiToolDO tool = toolMapper.selectById(id);
        if (tool == null) {
            throw exception(TOOL_NOT_EXISTS);
        }
        return tool;
    }

    /**
     * 校验工具存在，且由该用户创建
     */
    @VisibleForTesting
    AiToolDO validateToolEditable(Long id, Long userId) {
        AiToolDO tool = validateToolExists(id);
        if (userId == null || ObjUtil.notEqual(tool.getUserId(), userId)) {
            throw exception(TOOL_NOT_OWNER);
        }
        return tool;
    }

    // TODO @AI：这个记录到 agents md 里（租户唯一之类，不用在注释体现）；
    /**
     * 校验工具标识唯一：标识是对模型暴露的函数名
     */
    @VisibleForTesting
    void validateToolCodeUnique(Long id, String code) {
        AiToolDO tool = toolMapper.selectByCode(code);
        if (tool != null && ObjUtil.notEqual(tool.getId(), id)) {
            throw exception(TOOL_CODE_DUPLICATE, code);
        }
    }

    /**
     * 校验并构建工具：按类型只保留对应的配置，另一类型的字段置空；归属、公开状态不允许通过保存修改
     */
    private AiToolDO buildTool(AiToolSaveReqVO reqVO) {
        AiToolDO tool = BeanUtils.toBean(reqVO, AiToolDO.class).setUserId(null).setPublicStatus(null)
                .setCategory(StrUtil.blankToDefault(reqVO.getCategory(), null))
                .setInputSchema(StrUtil.blankToDefault(reqVO.getInputSchema(), null))
                .setOutputSchema(StrUtil.blankToDefault(reqVO.getOutputSchema(), null))
                .setVersion(StrUtil.blankToDefault(reqVO.getVersion(), "1.0.0"));
        // 1. 校验 JSON Schema：必须是 JSON 对象
        validateSchema(tool.getInputSchema(), "入参 JSON Schema");
        validateSchema(tool.getOutputSchema(), "出参 JSON Schema");

        // 2.1 内置工具：Bean 必须存在
        if (AiScriptTypeEnum.isBean(tool.getType())) {
            getToolBean(tool.getBeanName());
            return tool.setScriptCode(null);
        }
        // 2.2 自定义工具：Groovy 需要平台开启，保存时编译一次；未知类型拒绝
        scriptExecutor.validate(tool.getType(), tool.getScriptCode());
        return tool.setBeanName(null);
    }

    /**
     * 校验 JSON Schema 是 JSON 对象；为空时不校验
     */
    @VisibleForTesting
    static void validateSchema(String schema, String field) {
        if (schema == null) {
            return;
        }
        try {
            if (JsonUtils.parseTree(schema).isObject()) {
                return;
            }
        } catch (RuntimeException ignored) {
        }
        throw exception(TOOL_SCHEMA_INVALID, field);
    }

    // ========== 运行时 ==========

    @Override
    public List<AiToolDO> getUsableToolList(AiAgentDO agent, Long userId) {
        // 1. 获取 Agent 绑定的工具
        if (agent == null || CollUtil.isEmpty(agent.getToolIds())) {
            return Collections.emptyList();
        }
        List<AiToolDO> list = toolMapper.selectByIds(agent.getToolIds());
        // 2. 按会话用户过滤：启用，且本人所有或已公开
        return filterList(list, tool -> isToolUsable(tool, userId));
    }

    @Override
    public String executeTool(AiToolDO tool, String arguments) {
        // 1. 解析入参：必须是 JSON 对象
        String argumentsJson = StrUtil.blankToDefault(arguments, "{}");
        Map<String, Object> argumentMap;
        try {
            argumentMap = JsonUtils.parseMap(argumentsJson);
        } catch (RuntimeException e) {
            argumentMap = null;
        }
        if (argumentMap == null) {
            throw exception(TOOL_EXECUTE_FAIL, "入参必须是 JSON 对象");
        }

        // 2. 执行
        String result;
        try {
            if (AiScriptTypeEnum.isBean(tool.getType())) {
                Object bean = getToolBean(tool.getBeanName());
                result = bean instanceof AiCustomToolFunction
                        ? AiScriptExecutor.toResultText(((AiCustomToolFunction) bean).execute(argumentMap))
                        : ((ToolCallback) bean).call(argumentsJson);
            } else {
                result = scriptExecutor.execute(tool.getType(), tool.getScriptCode(), argumentMap);
            }
        } catch (ServiceException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("[executeTool][工具({}) 执行失败]", tool.getCode(), e);
            throw exception(TOOL_EXECUTE_FAIL, StrUtil.maxLength(
                    AiCommonUtils.getErrorMessage(e), 500));
        }

        // 3. 超出上限时截断
        int maxLength = aiProperties.getCustomTool().getMaxResultLength();
        return StrUtil.length(result) > maxLength ? result.substring(0, maxLength) + "…（结果过长，已截断）" : result;
    }

    /**
     * 获得内置工具绑定的 Bean：中立的 {@link AiCustomToolFunction}，或当前框架的 {@link ToolCallback}
     */
    private Object getToolBean(String beanName) {
        try {
            Object bean = applicationContext.getBean(beanName);
            if (bean instanceof AiCustomToolFunction || bean instanceof ToolCallback) {
                return bean;
            }
        } catch (BeansException ignored) {
        }
        throw exception(TOOL_BEAN_NOT_EXISTS, beanName);
    }

}
