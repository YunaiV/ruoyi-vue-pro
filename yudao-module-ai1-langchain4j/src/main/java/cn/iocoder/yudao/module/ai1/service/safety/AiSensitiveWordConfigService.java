package cn.iocoder.yudao.module.ai1.service.safety;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.safety.vo.AiSensitiveWordConfigSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.safety.AiSensitiveWordConfigDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AI 敏感词配置 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSensitiveWordConfigService {

    /**
     * 创建敏感词配置
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createSensitiveWordConfig(@Valid AiSensitiveWordConfigSaveReqVO createReqVO);

    /**
     * 更新敏感词配置
     *
     * @param updateReqVO 更新信息
     */
    void updateSensitiveWordConfig(@Valid AiSensitiveWordConfigSaveReqVO updateReqVO);

    /**
     * 开启、停用敏感词配置
     *
     * @param id     编号
     * @param status 状态
     */
    void updateSensitiveWordConfigStatus(Long id, Integer status);

    /**
     * 删除敏感词配置：仍被 Agent 选用时禁止删除
     *
     * @param id 编号
     */
    void deleteSensitiveWordConfig(Long id);

    /**
     * 获得敏感词配置
     *
     * @param id 编号
     * @return 敏感词配置
     */
    AiSensitiveWordConfigDO getSensitiveWordConfig(Long id);

    /**
     * 获得敏感词配置分页
     *
     * @param pageReqVO 分页查询
     * @return 敏感词配置分页
     */
    PageResult<AiSensitiveWordConfigDO> getSensitiveWordConfigPage(AiSensitiveWordConfigPageReqVO pageReqVO);

    /**
     * 获得已开启的敏感词配置列表
     *
     * @return 敏感词配置列表
     */
    List<AiSensitiveWordConfigDO> getEnabledSensitiveWordConfigList();

    /**
     * 校验敏感词配置可选用：存在且已开启
     *
     * @param id 编号
     * @return 敏感词配置
     */
    AiSensitiveWordConfigDO validateSensitiveWordConfigUsable(Long id);

    /**
     * 按 Agent 选用的敏感词配置处理用户输入
     *
     * 1. Agent 未开启敏感词过滤，或选用的配置不存在、已停用时，返回原文本
     * 2. 命中时按配置的动作处理：阻断抛出业务异常；替换返回替换后的文本；仅告警记录日志并返回原文本
     *
     * @param agent Agent
     * @param text  用户输入
     * @return 处理后的文本
     */
    String filterSensitiveWord(AiAgentDO agent, String text);

    /**
     * 构建 Agent 的敏感词系统指令：约束模型的回复
     *
     * @param agent Agent
     * @return 系统指令片段；Agent 未开启、配置不可用，或动作是仅告警时返回 null
     */
    String buildSensitiveWordPrompt(AiAgentDO agent);

}
