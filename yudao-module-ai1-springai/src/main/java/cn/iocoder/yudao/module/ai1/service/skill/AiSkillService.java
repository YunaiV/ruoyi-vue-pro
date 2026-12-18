package cn.iocoder.yudao.module.ai1.service.skill;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftOptimizeReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillDraftReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportGitRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillImportZipPreviewRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill.AiSkillSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * AI 技能 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSkillService {

    // ========== 我的 ==========

    /**
     * 新增【我的】技能，并生成 SKILL.md、scripts/、reference/
     *
     * @param createReqVO 创建信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createSkillMy(@Valid AiSkillSaveReqVO createReqVO, Long userId);

    /**
     * 导入【我的】技能：一个 ZIP 包对应一个技能
     *
     * 同名按名称精确匹配（区分大小写）；SKILL.md 头信息未指定版本时，新建用默认版本，覆盖保留原值
     *
     * @param zip              ZIP 字节
     * @param userId           用户编号
     * @param overwrite        我已有同名技能时是否覆盖：保留编号、状态、公开状态与 Agent 的绑定，替换简介、版本与全部文件；不覆盖时新建一个
     * @param updatePermission 是否拥有技能更新权限：只有确实覆盖已有技能时才需要
     * @return 编号
     */
    Long importSkillZipMy(byte[] zip, Long userId, boolean overwrite, boolean updatePermission);

    /**
     * 解析【我的】技能 ZIP 包，供导入前确认：只校验与解析，不落库
     *
     * 预览时还不知道是否覆盖，未指定版本时按新建返回默认版本
     *
     * @param zip    ZIP 字节
     * @param userId 用户编号
     * @return 解析结果
     */
    AiSkillImportZipPreviewRespVO previewSkillZipImportMy(byte[] zip, Long userId);

    /**
     * 从 Git 仓库导入【我的】技能：一次性拉取指定分支、子目录下的文件，不保存仓库地址与访问令牌，不做持续同步
     *
     * 同名与版本的处理同 {@link #importSkillZipMy(byte[], Long, boolean, boolean)}
     *
     * @param importReqVO      仓库信息
     * @param userId           用户编号
     * @param updatePermission 是否拥有技能更新权限：只有确实覆盖已有技能时才需要
     * @return 导入结果，含没有导入的文件
     */
    AiSkillImportGitRespVO importSkillGitMy(@Valid AiSkillImportGitReqVO importReqVO, Long userId, boolean updatePermission);

    /**
     * 更新【我的】技能
     *
     * @param updateReqVO 更新信息
     * @param userId      用户编号
     */
    void updateSkillMy(@Valid AiSkillSaveReqVO updateReqVO, Long userId);

    /**
     * 删除【我的】技能，及其全部文件
     *
     * @param id     编号
     * @param userId 用户编号
     */
    void deleteSkillMy(Long id, Long userId);

    /**
     * 校验技能属于指定用户
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 技能
     */
    AiSkillDO validateSkillOwner(Long id, Long userId);

    /**
     * 校验技能对指定用户可读：本人的，或已公开且启用的；审核管理员可读全部。不可读时按不存在处理
     *
     * @param id       编号
     * @param userId   用户编号
     * @param reviewer 是否为拥有审核权限的管理员
     * @return 技能
     */
    AiSkillDO validateSkillReadable(Long id, Long userId, boolean reviewer);

    // ========== 公开与管理 ==========

    /**
     * 更新技能的公开状态：上架、下架市场
     *
     * @param id           编号
     * @param publicStatus 是否公开
     */
    void updateSkillPublicStatus(Long id, Boolean publicStatus);

    /**
     * 查询技能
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
     * 查询技能分页
     *
     * @param pageReqVO 分页查询
     * @return 技能分页
     */
    PageResult<AiSkillDO> getSkillPage(AiSkillPageReqVO pageReqVO);

    /**
     * 按编号查询技能列表
     *
     * @param ids 编号集合
     * @return 技能列表
     */
    List<AiSkillDO> getSkillList(Collection<Long> ids);

    // ========== Agent 绑定 ==========

    /**
     * 查询指定用户可用的技能列表：启用，且已公开或属于该用户
     *
     * @param userId 用户编号；为空表示管理后台，只包含已公开的技能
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

    /**
     * 校验技能均已公开且启用，可被公开 Agent 绑定
     *
     * @param ids 编号集合
     */
    void validateSkillListPublic(Collection<Long> ids);

    // ========== 对话 ==========

    /**
     * 查询会话用户可用的 Agent 技能；同名歧义的技能不返回
     *
     * @param agent  Agent
     * @param userId 会话发起用户编号
     * @return 技能列表
     */
    List<AiSkillDO> getUsableSkillList(AiAgentDO agent, Long userId);

    /**
     * 读取 Agent 绑定技能的文件，供 read_skill 工具调用；每次读取都重新校验可用性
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
     * 生成 SKILL.md 草稿：按需求说明生成整篇，不参考当前内容；只返回文本，不落库
     *
     * @param userId 用户编号
     * @param reqVO  请求
     * @return SKILL.md 草稿
     */
    String generateSkillDraft(Long userId, @Valid AiSkillDraftReqVO reqVO);

    /**
     * 优化 / 改写 SKILL.md 草稿：基于当前内容；只返回文本，不落库
     *
     * @param userId 用户编号
     * @param reqVO  请求
     * @return SKILL.md 草稿
     */
    String optimizeSkillDraft(Long userId, @Valid AiSkillDraftOptimizeReqVO reqVO);

}
