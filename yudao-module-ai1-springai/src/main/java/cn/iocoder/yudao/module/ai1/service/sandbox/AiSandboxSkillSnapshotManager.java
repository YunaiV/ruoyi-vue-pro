package cn.iocoder.yudao.module.ai1.service.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillFileDO;
import cn.iocoder.yudao.module.ai1.enums.skill.AiSkillFileTypeEnum;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxSkillSnapshotBO;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillFileService;
import cn.iocoder.yudao.module.ai1.service.skill.AiSkillService;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import lombok.Value;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

// TODO @yunai：【要评审！！！】
/**
 * AI 沙箱的技能快照：每轮执行前，按会话用户当前可用的技能，把技能文件写到本会话的快照目录，供 Read 读取、Bash 运行其中的脚本
 *
 * 1. 目录：「实例的技能目录/会话编号/内容指纹」，其下每个技能一个子目录，保持 SKILL.md、scripts/、reference/ 结构；
 *    Docker 只读挂载实例的技能目录（稳定的父目录）到 /skills，快照在宿主侧原地增删，容器不需要重建
 * 2. 版本：按技能与文件内容计算指纹，内容不变时同一会话直接复用；变化时先写临时目录再原子改名，然后移除本会话的其它快照，
 *    撤权、解绑、修改、删除后的旧文件不再可见；同一轮的 Read、Bash 使用同一份快照
 * 3. 不信任文件名：技能名称、每一级文件名都重新校验（不能为空、. 或 ..，不含路径分隔符与控制字符），父链断裂、成环、
 *    同级重名（忽略大小写）的技能整个跳过；写入只在新建的临时目录中进行，不跟随符号链接
 * 4. 内容按 UTF-8 原样写入（技能文件只保存文本）；scripts/ 下的文件可执行，其余只读
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSandboxSkillSnapshotManager {

    /**
     * 技能名称：与技能管理的规则一致，只允许字母、数字、中划线
     */
    private static final Pattern SKILL_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9]+(-[A-Za-z0-9]+)*$");
    /**
     * 临时目录的前缀：写完后原子改名为内容指纹
     */
    private static final String TEMP_PREFIX = ".tmp-";
    /**
     * 内容指纹的长度（十六进制字符数）
     */
    private static final int FINGERPRINT_LENGTH = 32;

    @Resource
    private AiSkillService skillService;
    @Resource
    private AiSkillFileService skillFileService;

    /**
     * 同步本会话的技能快照
     *
     * @param skillsDirectory          实例的技能目录（宿主侧）
     * @param containerSkillsDirectory 容器内的技能目录；Runner 为空，工具直接使用宿主路径
     * @param sessionId                会话编号
     * @param agent                    Agent
     * @param userId                   会话用户编号：按它校验技能可用
     * @return 快照；没有可用技能时为 null（本会话的旧快照已移除）
     * @throws Exception 同步失败：调用方须调用 {@link #clear(Path, Long)} 移除旧快照
     */
    public AiSandboxSkillSnapshotBO sync(Path skillsDirectory, String containerSkillsDirectory, Long sessionId,
                                         AiAgentDO agent, Long userId) throws Exception {
        Path sessionDirectory = skillsDirectory.resolve(String.valueOf(sessionId));
        // 1. 当前可用的技能及文件：没有时移除本会话的旧快照
        List<SkillFiles> skills = loadSkills(agent, userId);
        if (skills.isEmpty()) {
            if (!clear(skillsDirectory, sessionId)) {
                throw new IOException("技能快照目录删除失败：" + sessionDirectory);
            }
            return null;
        }

        // 2. 快照目录：内容不变时复用，否则写临时目录后原子改名
        String fingerprint = buildFingerprint(skills);
        createDirectory(skillsDirectory);
        createDirectory(sessionDirectory);
        Path snapshot = sessionDirectory.resolve(fingerprint);
        if (!Files.isDirectory(snapshot, LinkOption.NOFOLLOW_LINKS)) {
            Path temp = sessionDirectory.resolve(TEMP_PREFIX + IdUtil.fastSimpleUUID());
            writeSnapshot(temp, skills);
            try {
                Files.move(temp, snapshot, StandardCopyOption.ATOMIC_MOVE);
            } catch (FileAlreadyExistsException e) {
                // 已存在同名的非目录：移除后重试一次
                deleteOrThrow(snapshot, sessionDirectory);
                Files.move(temp, snapshot, StandardCopyOption.ATOMIC_MOVE);
            }
        }

        // 3. 移除本会话的其它快照与残留的临时目录：旧版本不能继续被看到
        try (DirectoryStream<Path> children = Files.newDirectoryStream(sessionDirectory)) {
            for (Path child : children) {
                if (!fingerprint.equals(child.getFileName().toString())) {
                    deleteOrThrow(child, sessionDirectory);
                }
            }
        }
        List<AiSkillDO> snapshotSkills = new ArrayList<>();
        Map<Long, String> descriptions = new HashMap<>();
        for (SkillFiles skill : skills) {
            snapshotSkills.add(skill.skill());
            if (skill.description() != null) {
                descriptions.put(skill.skill().getId(), skill.description());
            }
        }
        return AiSandboxSkillSnapshotBO.builder().hostPath(snapshot)
                .path(containerSkillsDirectory != null ? containerSkillsDirectory + "/" + sessionId + "/" + fingerprint : snapshot.toString())
                .skills(snapshotSkills).descriptions(descriptions).build();
    }

    /**
     * 移除本会话的全部技能快照
     *
     * @return 是否已移除（含本来就没有）
     */
    public boolean clear(Path skillsDirectory, Long sessionId) {
        Path sessionDirectory = skillsDirectory.resolve(String.valueOf(sessionId));
        if (!Files.exists(sessionDirectory, LinkOption.NOFOLLOW_LINKS)) {
            return true;
        }
        return AiSandboxInstanceServiceImpl.deleteDirectory(sessionDirectory, String.valueOf(sessionId), skillsDirectory);
    }

    /**
     * 共享实例：校验并移除其它会话的过期快照。同一用户、同一 Agent 当前可用的技能相同，除与本轮快照指纹相同的目录外，
     * 其它内容（异指纹的快照、未完成的临时目录、非目录项）都已过期。调用方不加锁，在写入本会话的快照之后再调用本方法校验，
     * 见 {@link AiSandboxInstanceServiceImpl} 的技能快照同步
     *
     * 1. 正在执行的会话：仍在使用自己的快照，不移除；有过期内容时返回原因，由调用方让本轮不可用，待其完成后重试
     * 2. 其它会话：移除过期内容；无法移除时返回原因
     *
     * @param skillsDirectory     实例的技能目录（宿主侧）
     * @param sessionId           本会话编号：自己的快照已在同步时处理
     * @param snapshot            本轮的快照；没有可用技能时为空，此时其它会话的快照全部过期
     * @param executingSessionIds 正在执行的会话编号
     * @return 本轮不可用的原因；全部为当前内容时为 null
     */
    public String pruneOtherSessionList(Path skillsDirectory, Long sessionId, AiSandboxSkillSnapshotBO snapshot,
                                        Set<Long> executingSessionIds) {
        String fingerprint = snapshot != null ? snapshot.getHostPath().getFileName().toString() : null;
        Set<String> executingNames = convertSet(executingSessionIds, String::valueOf);
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(skillsDirectory)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                if (String.valueOf(sessionId).equals(name)) {
                    continue;
                }
                // 1. 非目录项（含符号链接）：不是任何会话的快照，移除
                if (!Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                    if (!AiSandboxInstanceServiceImpl.deleteDirectory(entry, name, skillsDirectory)) {
                        return "其它会话的旧技能快照无法移除，请稍后重试";
                    }
                    continue;
                }
                // 2. 会话目录：只保留与本轮指纹相同的快照目录
                boolean executing = executingNames.contains(name);
                try (DirectoryStream<Path> children = Files.newDirectoryStream(entry)) {
                    for (Path child : children) {
                        String childName = child.getFileName().toString();
                        if (childName.equals(fingerprint) && Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                            continue;
                        }
                        if (executing) {
                            return "同一 Agent 的其它会话仍在使用旧的技能快照，请等待其完成后重试";
                        }
                        if (!AiSandboxInstanceServiceImpl.deleteDirectory(child, childName, entry)) {
                            return "其它会话的旧技能快照无法移除，请稍后重试";
                        }
                    }
                }
            }
        } catch (IOException e) {
            log.warn("[pruneOtherSessionList][技能目录({}) 清理失败]", skillsDirectory, e);
            return "其它会话的旧技能快照无法确认，请稍后重试";
        }
        return null;
    }

    // ========== 读取技能 ==========

    /**
     * 技能及其文件
     *
     * @param skill       技能
     * @param files       文件与目录，key 为技能内的相对路径，按路径排序（上级目录在前）
     * @param description SKILL.md 头信息中的 description
     */
    @Value
    @Accessors(fluent = true)
    static class SkillFiles {

        AiSkillDO skill;
        TreeMap<String, AiSkillFileDO> files;
        String description;

    }

    /**
     * 读取会话用户当前可用的技能及其文件：名称不能作为目录名、文件树不合法或缺少 SKILL.md 的技能跳过
     *
     * @param agent  Agent
     * @param userId 会话用户编号
     * @return 技能及其文件，按技能名称排序；Agent 未开启技能时为空
     */
    private List<SkillFiles> loadSkills(AiAgentDO agent, Long userId) {
        if (!agent.getSkillEnabled() || CollUtil.isEmpty(agent.getSkillIds())) {
            return ImmutableList.of();
        }
        // 按会话用户重新取可用技能：已删除、停用、取消公开且不属于该用户、同名歧义的技能自动跳过
        List<AiSkillDO> usable = new ArrayList<>(skillService.getUsableSkillList(agent, userId));
        usable.sort(Comparator.comparing(AiSkillDO::getName));
        List<SkillFiles> result = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (AiSkillDO skill : usable) {
            // 技能名称作为目录名：重新校验，且忽略大小写不重复（大小写不敏感的文件系统上会互相覆盖）
            if (skill.getName() == null || !SKILL_NAME_PATTERN.matcher(skill.getName()).matches()
                    || !names.add(skill.getName().toLowerCase(Locale.ROOT))) {
                log.warn("[loadSkills][Agent({}) 的技能({}) 名称({})不能作为目录名，已跳过]", agent.getId(), skill.getId(), skill.getName());
                continue;
            }
            TreeMap<String, AiSkillFileDO> files = buildFilePaths(skillFileService.getSkillFileListBySkillId(skill.getId()));
            AiSkillFileDO skillFile = files != null ? files.get(AiSkillFileDO.NAME_SKILL) : null;
            if (skillFile == null || !AiSkillFileTypeEnum.isFile(skillFile.getType())) {
                log.warn("[loadSkills][Agent({}) 的技能({}) 文件树不合法或缺少 SKILL.md，已跳过]", agent.getId(), skill.getId());
                continue;
            }
            result.add(new SkillFiles(skill, files, parseDescription(skillFile.getContent())));
        }
        return result;
    }

    /**
     * 拼出技能内每个节点的相对路径
     *
     * @return 相对路径 → 节点；文件名不合法、父链断裂或成环、同级重名（忽略大小写）时返回 null
     */
    static TreeMap<String, AiSkillFileDO> buildFilePaths(List<AiSkillFileDO> skillFiles) {
        Map<Long, AiSkillFileDO> fileMap = convertMap(skillFiles, AiSkillFileDO::getId);
        TreeMap<String, AiSkillFileDO> result = new TreeMap<>();
        Set<String> lowerPaths = new HashSet<>();
        for (AiSkillFileDO skillFile : skillFiles) {
            List<String> names = new ArrayList<>();
            AiSkillFileDO current = skillFile;
            // 沿父链向上，最多遍历节点总数次：超过即成环
            for (int i = 0; ; i++) {
                if (i > fileMap.size() || !isValidFileName(current.getName())) {
                    return null;
                }
                names.add(0, current.getName());
                if (ObjUtil.equal(current.getParentId(), AiSkillFileDO.PARENT_ID_ROOT)) {
                    break;
                }
                current = fileMap.get(current.getParentId());
                if (current == null || !AiSkillFileTypeEnum.isDirectory(current.getType())) {
                    return null;
                }
            }
            String path = String.join("/", names);
            if (!lowerPaths.add(path.toLowerCase(Locale.ROOT))) {
                return null;
            }
            result.put(path, skillFile);
        }
        return result;
    }

    /**
     * 校验文件名：不能为空、. 或 ..，不含路径分隔符、控制字符，以及 Windows 不允许的字符与结尾的空格、点
     */
    static boolean isValidFileName(String name) {
        return StrUtil.isNotEmpty(name) && name.length() <= AiSkillUtils.NAME_MAX_LENGTH
                && !StrUtil.equalsAny(name, ".", "..")
                && !StrUtil.containsAny(name, '/', '\\', ':', '*', '?', '"', '<', '>', '|')
                && name.chars().noneMatch(Character::isISOControl)
                && !StrUtil.endWithAny(name, " ", ".");
    }

    /**
     * 解析 SKILL.md 头信息中的 description；解析失败时返回 null，不影响快照
     */
    private static String parseDescription(String content) {
        try {
            return AiSkillUtils.parseFrontmatter(content).get("description");
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ========== 写入快照 ==========

    /**
     * 计算内容指纹：技能名称、每个节点的路径、类型与内容都参与，任一变化都会得到新的快照目录
     */
    static String buildFingerprint(List<SkillFiles> skills) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (SkillFiles skill : skills) {
            update(digest, "skill:" + skill.skill().getName());
            skill.files().forEach((path, file) -> {
                update(digest, "node:" + file.getType() + ":" + path);
                byte[] content = getContentBytes(file);
                update(digest, "size:" + content.length);
                digest.update(content);
            });
        }
        return HexUtil.encodeHexStr(digest.digest()).substring(0, FINGERPRINT_LENGTH);
    }

    /**
     * 把一段文本计入指纹，末尾追加分隔字节，避免相邻文本拼接后产生歧义
     */
    private static void update(MessageDigest digest, String text) {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    /**
     * 取文件内容的 UTF-8 字节；目录没有内容，返回空数组
     */
    private static byte[] getContentBytes(AiSkillFileDO file) {
        return AiSkillFileTypeEnum.isFile(file.getType()) ? StrUtil.nullToEmpty(file.getContent()).getBytes(StandardCharsets.UTF_8)
                : new byte[0];
    }

    /**
     * 把技能文件写入临时目录：每个技能一个子目录，路径越界时失败；scripts/ 下的文件可执行，其余只读
     */
    private static void writeSnapshot(Path temp, List<SkillFiles> skills) throws IOException {
        createDirectory(temp);
        for (SkillFiles skill : skills) {
            Path skillDirectory = temp.resolve(skill.skill().getName());
            createDirectory(skillDirectory);
            // 按路径排序写入，上级目录先于下级
            for (Map.Entry<String, AiSkillFileDO> entry : skill.files().entrySet()) {
                Path target = skillDirectory.resolve(entry.getKey()).normalize();
                if (!target.startsWith(skillDirectory)) {
                    throw new IOException("技能文件路径越界：" + entry.getKey());
                }
                if (AiSkillFileTypeEnum.isDirectory(entry.getValue().getType())) {
                    createDirectory(target);
                    continue;
                }
                createDirectory(target.getParent());
                Files.write(target, getContentBytes(entry.getValue()), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                setPermissions(target, entry.getKey().startsWith(AiSkillUtils.DIRECTORY_NAME_SCRIPTS + "/") ? "r-xr-xr-x" : "r--r--r--");
            }
        }
    }

    /**
     * 创建目录（已存在的必须是真实目录，不能是符号链接）；容器用户可读、可进入
     */
    private static void createDirectory(Path directory) throws IOException {
        if (Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.createDirectory(directory);
        setPermissions(directory, "rwxr-xr-x");
    }

    /**
     * 设置 POSIX 权限；文件系统不支持 POSIX 权限时跳过
     */
    private static void setPermissions(Path path, String permissions) throws IOException {
        // Windows 不支持 POSIX 权限：不设置，避免只读属性导致之后删除失败
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
        }
    }

    /**
     * 删除快照目录或文件，失败时抛出异常，由调用方让本轮同步失败
     */
    private static void deleteOrThrow(Path path, Path anchor) throws IOException {
        if (!AiSandboxInstanceServiceImpl.deleteDirectory(path, path.getFileName().toString(), anchor)) {
            throw new IOException("技能快照删除失败：" + path);
        }
    }

}
