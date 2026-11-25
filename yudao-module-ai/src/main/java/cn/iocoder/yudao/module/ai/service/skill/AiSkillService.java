package cn.iocoder.yudao.module.ai.service.skill;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

// TODO @AI：“所有者取自登录用户，默认私有；同一租户同一所有者下名称不能重复，并发写入串行校验”类似这种注释，是不是奇偶去掉噢。我们的整体注释，不会过于复杂噢；
/**
 * AI 技能 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSkillService {

    // ========== 我的 ==========

    /**
     * 创建【我的】技能，并生成固定文件 SKILL.md、scripts/、reference/
     *
     * 所有者取自登录用户，默认私有；同一租户同一所有者下名称不能重复，并发写入串行校验
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createSkillMy(@Valid AiSkillSaveReqVO createReqVO, Long userId);

    /**
     * 导入【我的】技能：单个 ZIP 包对应一个技能，名称与简介取自 SKILL.md 头信息，默认私有、启用
     *
     * 先校验整包，再与在线新建共用一次事务写入技能与文件，失败整包回滚
     *
     * @param zip    ZIP 字节
     * @param userId 用户编号
     * @return 编号
     */
    Long importSkillMy(byte[] zip, Long userId);

    /**
     * 更新【我的】技能：名称创建后不可修改，只更新简介、版本、状态；公开后本人仍可更新
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateSkillMy(@Valid AiSkillSaveReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】技能，并删除其全部文件；被 Agent 使用时禁止删除
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteSkillMy(Long id, Long userId);

    /**
     * 校验技能属于指定用户，用于编辑、删除、文件维护
     *
     * 归属为空的旧技能不属于任何用户
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 技能
     */
    AiSkillDO validateSkillOwner(Long id, Long userId);

    /**
     * 校验技能对指定用户可读：本人的技能，或同租户已公开且启用的技能；拥有审核权限的管理员可读全部
     *
     * @param id       编号
     * @param userId   用户编号
     * @param reviewer 是否为拥有审核权限的管理员
     * @return 技能
     */
    AiSkillDO validateSkillReadable(Long id, Long userId, boolean reviewer);

    // ========== 公开与管理 ==========

    /**
     * 更新技能的公开状态（上架、下架广场），仅管理员在控制台操作
     *
     * 公开时校验本租户广场没有同名技能；下架保留 Agent 引用
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateSkillPublicStatus(Long id, Boolean publicStatus);

    /**
     * 获得技能
     *
     * @param id 编号
     * @return 技能
     */
    AiSkillDO getSkill(Long id);

    /**
     * 校验技能是否存在
     *
     * @param id 编号
     * @return 技能
     */
    AiSkillDO validateSkillExists(Long id);

    /**
     * 获得技能分页
     *
     * @param pageReqVO 分页查询
     * @return 技能分页
     */
    PageResult<AiSkillDO> getSkillPage(AiSkillPageReqVO pageReqVO);

    /**
     * 获得技能列表
     *
     * @param ids 编号集合
     * @return 技能列表
     */
    List<AiSkillDO> getSkillList(Collection<Long> ids);

    // ========== Agent 绑定 ==========

    /**
     * 获得指定用户可用的技能列表：启用，且已公开或属于该用户
     *
     * @param userId 用户编号；为空表示管理后台，只包含公开的与归属为空的技能
     * @return 技能列表
     */
    List<AiSkillDO> getUsableSkillList(Long userId);

    /**
     * 校验技能均可被指定用户的 Agent 绑定
     *
     * @param ids    编号集合
     * @param userId Agent 创建用户编号
     */
    void validateSkillListUsable(Collection<Long> ids, Long userId);

    // ========== 对话 ==========

    /**
     * 获得会话用户当前可读的 Agent 技能：Agent 绑定、启用，且本人或已公开；同名歧义的技能不返回
     *
     * @param agent  Agent
     * @param userId 会话发起用户编号
     * @return 技能列表
     */
    List<AiSkillDO> getUsableSkillList(AiAgentDO agent, Long userId);

    /**
     * 读取 Agent 绑定技能的文件，供 read_skill 工具调用
     *
     * 每次读取都按会话用户重新校验：Agent 仍开启并绑定该技能、技能仍启用且对会话用户可读、文件存在；
     * 路径只允许技能内的相对路径；结果超过 16000 字时截断并注明
     *
     * @param agentId   Agent 编号
     * @param userId    会话发起用户编号
     * @param skillName 技能名称
     * @param path      文件相对路径；为空时读取 SKILL.md，并附上技能内的文件列表
     * @return 返回给模型的文本；读取失败、拒绝时也返回说明文本
     */
    String readSkillFile(Long agentId, Long userId, String skillName, String path);

    // ========== AI 生成 ==========

    /**
     * 用默认对话模型生成或优化 SKILL.md 草稿，只返回文本，不落库
     *
     * 请求带当前内容时为优化，否则为生成；仅技能所有者可调用
     *
     * @param userId 用户编号
     * @param reqVO  请求
     * @return SKILL.md 草稿
     */
    String generateSkillDraft(Long userId, @Valid AiSkillDraftReqVO reqVO);

}
