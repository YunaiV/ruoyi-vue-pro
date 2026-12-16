package cn.iocoder.yudao.module.ai1.service.hook;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.hook.vo.AiHookSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.hook.AiHookDO;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * AI Hook Service 接口
 *
 * @author 芋道源码
 */
public interface AiHookService {

    /**
     * 创建自定义 Hook：只有超级管理员可以操作，脚本在保存时预编译
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createHook(@Valid AiHookSaveReqVO createReqVO);

    /**
     * 更新自定义 Hook：只有超级管理员可以操作；内置 Hook 不能修改
     *
     * @param updateReqVO 更新信息
     */
    void updateHook(@Valid AiHookSaveReqVO updateReqVO);

    /**
     * 开启、停用 Hook：内置、自定义都可以
     *
     * @param id     编号
     * @param status 状态
     */
    void updateHookStatus(Long id, Integer status);

    /**
     * 删除自定义 Hook：只有超级管理员可以操作；内置 Hook、仍被 Agent 选用的 Hook 不能删除
     *
     * @param id 编号
     */
    void deleteHook(Long id);

    /**
     * 获得 Hook
     *
     * @param id 编号
     * @return Hook
     */
    AiHookDO getHook(Long id);

    /**
     * 获得 Hook 分页：查询前同步当前租户的内置 Hook
     *
     * @param pageReqVO 分页查询
     * @return Hook 分页
     */
    PageResult<AiHookDO> getHookPage(AiHookPageReqVO pageReqVO);

    /**
     * 获得已开启的 Hook 列表：查询前同步当前租户的内置 Hook
     *
     * @return Hook 列表
     */
    List<AiHookDO> getEnabledHookList();

    /**
     * 校验 Hook 可选用：都存在且已开启
     *
     * @param ids 编号集合
     */
    void validateHookListUsable(Collection<Long> ids);

    /**
     * 构建 Agent 本条回复的 Hook 链：按 Agent 的选择顺序，跳过不存在、已停用、加载失败的 Hook
     *
     * @param agent     Agent
     * @param userId    会话的用户编号
     * @param sessionId 会话编号
     * @param messageId 助手消息编号
     * @return Hook 链；Agent 没有选用 Hook 时是空链
     */
    AiAgentHookChain buildAgentHookChain(AiAgentDO agent, Long userId, Long sessionId, Long messageId);

}
