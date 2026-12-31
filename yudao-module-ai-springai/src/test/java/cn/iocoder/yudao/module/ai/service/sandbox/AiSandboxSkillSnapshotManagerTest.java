package cn.iocoder.yudao.module.ai.service.sandbox;

import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai.enums.skill.AiSkillFileTypeEnum;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSandboxSkillSnapshotManager} 的单元测试：覆盖文件名校验、相对路径拼接（父链断裂、成环、同级重名）与内容指纹
 *
 * @author 芋道源码
 */
public class AiSandboxSkillSnapshotManagerTest {

    @Test
    public void testIsValidFileName() {
        assertTrue(AiSandboxSkillSnapshotManager.isValidFileName("SKILL.md"));
        assertTrue(AiSandboxSkillSnapshotManager.isValidFileName("说明.txt"));
        for (String name : new String[]{null, "", ".", "..", "a/b", "a\\b", "a:b", "a?b", "a\nb", "a ", "a."}) {
            assertFalse(AiSandboxSkillSnapshotManager.isValidFileName(name), String.valueOf(name));
        }
    }

    @Test
    public void testBuildFilePaths() {
        // 正常：保持相对路径，上级目录在前
        TreeMap<String, AiSkillFileDO> paths = AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(
                file(1L, 0L, "SKILL.md"), directory(2L, 0L, "scripts"), file(3L, 2L, "run.sh")));
        assertNotNull(paths);
        assertEquals(ImmutableList.of("SKILL.md", "scripts", "scripts/run.sh"), ImmutableList.copyOf(paths.keySet()));
        // 父链断裂、父节点是文件、成环、同级重名（忽略大小写）：整个技能跳过
        assertNull(AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md"), file(3L, 99L, "run.sh"))));
        assertNull(AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md"), file(3L, 1L, "run.sh"))));
        assertNull(AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(directory(1L, 2L, "a"), directory(2L, 1L, "b"))));
        assertNull(AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md"), file(2L, 0L, "skill.md"))));
    }

    @Test
    public void testBuildFingerprint() throws Exception {
        AiSkillDO skill = new AiSkillDO().setId(1L).setName("demo");

        // 调用
        String v1 = AiSandboxSkillSnapshotManager.buildFingerprint(ImmutableList.of(new AiSandboxSkillSnapshotManager.SkillFiles(skill,
                AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md").setContent("a"))), null)));
        String same = AiSandboxSkillSnapshotManager.buildFingerprint(ImmutableList.of(new AiSandboxSkillSnapshotManager.SkillFiles(skill,
                AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md").setContent("a"))), null)));
        String v2 = AiSandboxSkillSnapshotManager.buildFingerprint(ImmutableList.of(new AiSandboxSkillSnapshotManager.SkillFiles(skill,
                AiSandboxSkillSnapshotManager.buildFilePaths(ImmutableList.of(file(1L, 0L, "SKILL.md").setContent("b"))), null)));
        // 断言：内容相同指纹相同；内容变化（即使更新时间没变）指纹变化
        assertEquals(32, v1.length());
        assertEquals(v1, same);
        assertNotEquals(v1, v2);
    }

    private static AiSkillFileDO file(Long id, Long parentId, String name) {
        return new AiSkillFileDO().setId(id).setParentId(parentId).setName(name).setType(AiSkillFileTypeEnum.FILE.getType()).setContent("");
    }

    private static AiSkillFileDO directory(Long id, Long parentId, String name) {
        return new AiSkillFileDO().setId(id).setParentId(parentId).setName(name).setType(AiSkillFileTypeEnum.DIRECTORY.getType());
    }

}
