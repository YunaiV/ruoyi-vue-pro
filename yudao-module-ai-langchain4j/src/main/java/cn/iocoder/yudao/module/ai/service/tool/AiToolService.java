package cn.iocoder.yudao.module.ai.service.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.tool.vo.AiToolTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.tool.AiToolDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 工具 Service 接口
 *
 * @author 芋道源码
 */
public interface AiToolService {

    /**
     * 获得工具
     *
     * @param id 编号
     * @return 工具
     */
    AiToolDO getTool(Long id);

    /**
     * 按编号查询工具列表
     *
     * @param ids 编号集合
     * @return 工具列表
     */
    List<AiToolDO> getToolList(Collection<Long> ids);

    /**
     * 获得工具 Map
     *
     * @param ids 编号集合
     * @return 工具 Map，key 为编号
     */
    default Map<Long, AiToolDO> getToolMap(Collection<Long> ids) {
        return convertMap(getToolList(ids), AiToolDO::getId);
    }

    /**
     * 获得工具分页
     *
     * @param pageReqVO 分页查询
     * @return 工具分页
     */
    PageResult<AiToolDO> getToolPage(AiToolPageReqVO pageReqVO);

    /**
     * 获得内置工具可绑定的 Spring Bean 名称列表
     *
     * @return Bean 名称列表
     */
    List<String> getToolBeanNameList();

    // ========== 我的、市场 ==========

    /**
     * 创建【我的】工具
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createToolMy(@Valid AiToolSaveReqVO createReqVO, Long userId);

    /**
     * 更新【我的】工具
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateToolMy(@Valid AiToolSaveReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】工具：被 Agent 使用时不能删除
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteToolMy(Long id, Long userId);

    /**
     * 试运行【我的】工具
     *
     * @param reqVO  试运行信息
     * @param userId 用户编号
     * @return 试运行结果
     */
    AiToolTestRespVO testToolMy(@Valid AiToolTestReqVO reqVO, Long userId);

    /**
     * 更新工具的公开状态（上架、下架市场），仅管理后台
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateToolPublicStatus(Long id, Boolean publicStatus);

    /**
     * 获得指定用户可用的工具列表：启用，且已公开或属于该用户
     *
     * @param userId 用户编号
     * @return 工具列表
     */
    List<AiToolDO> getUsableToolList(Long userId);

    /**
     * 校验工具均可被指定用户的 Agent 绑定
     *
     * @param ids    编号集合
     * @param userId Agent 创建用户编号
     */
    void validateToolListUsable(Collection<Long> ids, Long userId);

    /**
     * 校验工具均已公开且启用，可被公开 Agent 绑定
     *
     * @param ids 编号集合
     */
    void validateToolListPublic(Collection<Long> ids);

    // ========== 运行时 ==========

    /**
     * 获得 Agent 当前可用的工具：Agent 绑定、启用、且本人所有或已公开（按会话用户复查）
     *
     * @param agent  Agent
     * @param userId 会话用户编号
     * @return 工具列表
     */
    List<AiToolDO> getUsableToolList(AiAgentDO agent, Long userId);

    /**
     * 执行工具：内置工具调用绑定的 Bean，自定义工具执行脚本
     *
     * @param tool      工具
     * @param arguments 入参，JSON 对象文本；为空时按 {} 执行
     * @return 结果文本，超出上限时截断
     */
    String executeTool(AiToolDO tool, String arguments);

}
