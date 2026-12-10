package cn.iocoder.yudao.module.ai1.service.skill;

import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileContentReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileCreateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileMoveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.file.AiSkillFileRenameReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * AI 技能文件 Service 接口
 *
 * @author 芋道源码
 */
public interface AiSkillFileService {

    /**
     * 新增技能的固定文件：SKILL.md（含头信息）、scripts/、reference/
     *
     * @param skill 技能
     */
    void createDefaultSkillFileList(AiSkillDO skill);

    /**
     * 按解析后的 ZIP 包新增技能的文件树：SKILL.md、scripts/、reference/ 固定且锁定，其它节点不锁定
     *
     * @param skill  技能
     * @param parsed 解析结果，已校验大小、类型、头信息
     */
    void createImportedSkillFileList(AiSkillDO skill, AiSkillUtils.ParsedSkill parsed);

    /**
     * 查询技能 SKILL.md 头信息中的 description，即模型看到的说明；头信息缺失或损坏的技能不在结果中
     *
     * @param skillIds 技能编号集合
     * @return 说明 Map，key 为技能编号
     */
    Map<Long, String> getSkillDescriptionMap(Collection<Long> skillIds);

    /**
     * 新增技能目录或文件：文件只允许文本类型，并填充默认内容
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createSkillFile(@Valid AiSkillFileCreateReqVO createReqVO);

    /**
     * 重命名节点；固定节点禁止
     *
     * @param renameReqVO 重命名信息
     */
    void renameSkillFile(@Valid AiSkillFileRenameReqVO renameReqVO);

    /**
     * 移动节点；固定节点禁止，且不能移入自身或其后代
     *
     * @param moveReqVO 移动信息
     */
    void moveSkillFile(@Valid AiSkillFileMoveReqVO moveReqVO);

    /**
     * 更新技能文件内容：校验大小；SKILL.md 还要校验头信息（不回写技能简介）
     *
     * @param contentReqVO 内容信息
     */
    void updateSkillFileContent(@Valid AiSkillFileContentReqVO contentReqVO);

    /**
     * 删除节点；固定节点禁止，目录递归删除后代
     *
     * @param id 编号
     */
    void deleteSkillFile(Long id);

    /**
     * 删除技能下的全部节点（技能删除时调用）
     *
     * @param skillId 技能编号
     */
    void deleteSkillFileListBySkillId(Long skillId);

    /**
     * 查询技能文件，包含文件内容
     *
     * @param id 编号
     * @return 节点
     */
    AiSkillFileDO getSkillFile(Long id);

    /**
     * 查询技能下的全部节点，包含文件内容；目录优先、按排序号升序
     *
     * @param skillId 技能编号
     * @return 节点列表
     */
    List<AiSkillFileDO> getSkillFileListBySkillId(Long skillId);

    /**
     * 查询技能的文件数量（不含目录）
     *
     * @param skillIds 技能编号集合
     * @return 文件数量 Map，key 为技能编号
     */
    Map<Long, Integer> getSkillFileCountMap(Collection<Long> skillIds);

    /**
     * 查询技能下全部文件的相对路径，例如 reference/guide.md
     *
     * @param skillId 技能编号
     * @return 相对路径列表
     */
    List<String> getSkillFilePathList(Long skillId);

    /**
     * 按相对路径读取技能的文件，供对话时的技能工具使用
     *
     * @param skill 技能
     * @param path  相对路径，例如 reference/guide.md；不允许绝对路径、. 和 ..
     * @return 文件内容；路径不合法、不存在或是目录时，返回说明文本
     */
    String readSkillFile(AiSkillDO skill, String path);

}
