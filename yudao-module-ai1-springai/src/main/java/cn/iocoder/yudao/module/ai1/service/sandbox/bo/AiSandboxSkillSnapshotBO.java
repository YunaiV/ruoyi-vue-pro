package cn.iocoder.yudao.module.ai1.service.sandbox.bo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * AI 沙箱的技能快照：本轮执行前按会话用户同步的技能文件，目录为「技能目录/会话编号/内容指纹」，其下每个技能一个子目录
 *
 * 快照只读；内容不变时同一会话直接复用，变化时整体换成新目录并移除旧目录，本轮的 Read、Bash 都使用这一份
 *
 * @author 芋道源码
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSandboxSkillSnapshotBO {

    /**
     * 宿主侧的快照目录
     */
    private Path hostPath;
    /**
     * 工具看到的快照目录：Docker 为容器内路径（/skills/会话编号/内容指纹），Runner 为宿主机路径
     */
    private String path;
    /**
     * 快照中的技能
     */
    private List<AiSkillDO> skills;
    /**
     * 模型说明，即 SKILL.md 头信息的 description，key 为技能编号；取自快照中的 SKILL.md
     */
    private Map<Long, String> descriptions;

}
