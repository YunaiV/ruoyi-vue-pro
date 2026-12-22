package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ByteUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillFileDO;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.EmptyProgressMonitor;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.treewalk.TreeWalk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SKILL_FILE_SKILL_MD_INVALID;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SKILL_IMPORT_INVALID;

/**
 * AI 技能工具类：技能文件的限制常量、SKILL.md 头信息的解析与校验，以及技能 ZIP 包、Git 仓库文件的解析
 *
 * ZIP 包：单包单技能，只在内存中解析，不写磁盘
 * 1. 根级必须有 SKILL.md，允许被单一顶层目录包裹；头信息 name、description 必须齐全
 * 2. 只接受 UTF-8 文本文件（md、txt、json、yaml、yml、csv）；拒绝路径穿越、绝对路径、反斜杠、符号链接、重复条目、首尾带空白的名称
 * 3. 限制压缩包大小、条目数、目录深度，并按实际解压字节限制单文件与合计，防止压缩炸弹
 *
 * Git 仓库：一次性读出某个分支、某个目录下的文件，不保留仓库，不做持续同步；校验与 ZIP 包一致，
 * 区别是仓库里常带有技能用不到的文件（脚本、图片、许可证），类型不支持的文件跳过并告知用户，不整体拒绝
 * 1. 只拉取指定的一个分支（裸仓库、不拉标签；JDK8 的 JGit 5.13 不支持浅克隆，会带上该分支的历史），不检出到工作区：
 *    文件直接从对象库读取，不会在磁盘上落地符号链接，也不会触发检出阶段的过滤器
 * 2. 只允许 http / https 地址；填写访问令牌时只允许 https，避免明文发送；访问令牌只用于本次拉取，不保存、不写日志
 * 3. 限制总耗时与下载体积；失败时只返回归类后的原因，不回显远端的原始报错
 *
 * @author 芋道源码
 */
@Slf4j
public final class AiSkillUtils {

    /**
     * 固定目录：scripts，只作为文本保存，不执行
     */
    public static final String DIRECTORY_NAME_SCRIPTS = "scripts";
    /**
     * 固定目录：reference，存放参考文档
     */
    public static final String DIRECTORY_NAME_REFERENCE = "reference";

    /**
     * 文件类型：Markdown，例如 SKILL.md
     */
    public static final String FILE_TYPE_MD = "md";
    /**
     * 允许的文件类型：只保存文本文件
     */
    public static final List<String> FILE_TYPES = Collections.unmodifiableList(
            Arrays.asList(FILE_TYPE_MD, "txt", "json", "yaml", "yml", "csv"));
    /**
     * 单个文件的最大字节数：256 KB
     */
    public static final int FILE_SIZE_MAX = 256 * 1024;
    /**
     * 单个技能文件合计的最大字节数：2 MB
     */
    public static final int TOTAL_SIZE_MAX = 2 * 1024 * 1024;
    /**
     * 文件、目录名称的最大长度
     */
    public static final int NAME_MAX_LENGTH = 200;
    /**
     * 技能名称的最大长度
     */
    public static final int SKILL_NAME_MAX_LENGTH = 100;
    /**
     * SKILL.md 头信息 description 的最大长度
     */
    public static final int DESCRIPTION_MAX_LENGTH = 1024;
    /**
     * 版本的最大长度，与 {@link cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO#getVersion()} 的字段长度一致
     */
    public static final int VERSION_MAX_LENGTH = 32;

    /**
     * 压缩包的最大字节数：4 MB
     */
    public static final int ZIP_SIZE_MAX = 4 * 1024 * 1024;
    /**
     * 压缩包的最大条目数（含目录）
     */
    public static final int ENTRY_COUNT_MAX = 200;
    /**
     * 路径的最大层级数（含文件名）
     */
    static final int DEPTH_MAX = 6;
    /**
     * 解压后总字节数与压缩包字节数的最大比值
     */
    static final int COMPRESSION_RATIO_MAX = 100;
    /**
     * 解压后总字节数超过该值才检查压缩比，避免小包误判：64 KB
     */
    static final int RATIO_CHECK_MIN_BYTES = 64 * 1024;
    /**
     * Windows 盘符开头的路径段，例如 C: 或 C:evil.md 的首段
     */
    private static final Pattern DRIVE_PATTERN = Pattern.compile("^[A-Za-z]:.*");

    /**
     * 技能名称格式，与 {@link cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill.AiSkillSaveReqVO#getName()} 一致
     */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z0-9]+(-[A-Za-z0-9]+)*$");

    /**
     * Git 拉取时单次网络读写的超时，单位：秒
     */
    private static final int GIT_IO_TIMEOUT_SECONDS = 30;
    /**
     * Git 一次拉取的最长耗时，单位：毫秒
     */
    private static final long GIT_FETCH_TIMEOUT_MILLIS = 120_000L;
    /**
     * Git 一次拉取下载到本地的最大字节数：100 MB。会带上该分支的全部历史对象
     */
    private static final long GIT_DOWNLOAD_SIZE_MAX = 100L * 1024 * 1024;
    /**
     * Git 拉取时检查下载体积的最小间隔，单位：毫秒
     */
    private static final long GIT_SIZE_CHECK_INTERVAL_MILLIS = 500L;
    /**
     * 返回给用户的「没有导入的文件」最多列出的条数
     */
    private static final int GIT_SKIPPED_PATH_MAX = 50;
    /**
     * Git 使用访问令牌时的用户名：GitHub、GitLab、Gitee 的个人访问令牌都接受
     */
    private static final String GIT_TOKEN_USERNAME = "oauth2";

    /**
     * ZIP 包、Git 仓库文件的解析结果
     */
    @Value
    @Accessors(fluent = true)
    public static class ParsedSkill {

        /**
         * 技能名称，取自 SKILL.md 头信息
         */
        String name;
        /**
         * 头信息中的 description
         */
        String description;
        /**
         * 头信息中的 version；没有写、或超过长度上限时为 null
         */
        String version;
        /**
         * 目录相对路径（含文件的上级目录），按层级由浅到深
         */
        List<String> directories;
        /**
         * 文件，按路径排序
         */
        List<ParsedFile> files;

    }

    /**
     * ZIP 包中解析出的文件
     */
    @Value
    @Accessors(fluent = true)
    public static class ParsedFile {

        /**
         * 相对技能根目录的路径
         */
        String path;
        /**
         * UTF-8 文本内容
         */
        String content;

    }

    /**
     * Git 仓库的拉取结果
     */
    @Value
    @Accessors(fluent = true)
    public static class GitFetchResult {

        /**
         * 文件，key 为相对技能目录的路径；只包含允许导入的类型
         */
        Map<String, byte[]> files;
        /**
         * 没有导入的文件数量：类型不支持、符号链接、子模块
         */
        int skippedCount;
        /**
         * 没有导入的文件路径，最多 {@link #GIT_SKIPPED_PATH_MAX} 条
         */
        List<String> skippedPaths;

    }

    // ========== SKILL.md 头信息 ==========

    /**
     * 校验 SKILL.md 头信息：name、description 齐全，name 与指定名称一致
     *
     * @param expectedName 期望的技能名称
     * @param content      SKILL.md 内容
     * @return 头信息中的 description
     */
    public static String validateFrontmatter(String expectedName, String content) {
        Map<String, String> frontmatter = parseFrontmatter(content);
        // 1. 校验 name
        String name = frontmatter.get("name");
        if (StrUtil.isBlank(name)) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID, "缺少 name");
        }
        if (ObjUtil.notEqual(name, expectedName)) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID,
                    StrUtil.format("name({}) 必须与技能名称({})一致", name, expectedName));
        }

        // 2. 校验 description：单行，且不超过长度上限
        String description = frontmatter.get("description");
        if (StrUtil.isBlank(description)) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID, "缺少 description");
        }
        if (StrUtil.startWithAny(description, ">", "|")) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID, "description 需要写在一行");
        }
        if (description.length() > DESCRIPTION_MAX_LENGTH) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID,
                    StrUtil.format("description 不能超过 {} 个字符", DESCRIPTION_MAX_LENGTH));
        }
        return description;
    }

    /**
     * 解析 SKILL.md 头信息：以 --- 行开始、以 --- 行结束，逐行解析顶层的 key: value
     *
     * 只支持单行的值，不引入完整的 YAML 解析，保持与已有 SKILL.md 的解析结果一致
     *
     * @param content SKILL.md 内容
     * @return 头信息的键值；值已去掉首尾空白与成对的引号
     */
    public static Map<String, String> parseFrontmatter(String content) {
        // 1. 定位头信息：兼容 BOM、Windows 换行
        String text = StrUtil.removePrefix(StrUtil.nullToEmpty(content), "\uFEFF").replace("\r\n", "\n");
        if (!text.startsWith("---\n")) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID, "必须以 --- 开头");
        }
        int end = text.indexOf("\n---", 3);
        if (end < 0) {
            throw exception(SKILL_FILE_SKILL_MD_INVALID, "缺少结束的 ---");
        }

        // 2. 逐行解析顶层的 key: value；跳过缩进行（嵌套或多行的值）、注释行
        Map<String, String> frontmatter = new HashMap<>();
        String block = end >= 4 ? text.substring(4, end) : "";
        for (String line : block.split("\n")) {
            int index = line.indexOf(':');
            if (index <= 0 || Character.isWhitespace(line.charAt(0)) || line.startsWith("#")) {
                continue;
            }
            frontmatter.put(line.substring(0, index).trim(), unquote(line.substring(index + 1).trim()));
        }
        return frontmatter;
    }

    /**
     * 去掉值两端成对的单引号或双引号，例如 "订单统计" 解析为 订单统计
     */
    private static String unquote(String value) {
        if (value.length() >= 2 && (StrUtil.isWrap(value, '"') || StrUtil.isWrap(value, '\''))) {
            return StrUtil.sub(value, 1, -1).trim();
        }
        return value;
    }

    // ========== ZIP 包 ==========

    /**
     * 解析技能 ZIP 包：校验通过后返回技能名称、描述、目录与文件，任一校验失败抛出 SKILL_IMPORT_INVALID
     *
     * 不使用 Hutool ZipUtil：需要边解压边按实际字节计数、拒绝符号链接，并把各类错误转换为明确的提示
     *
     * @param zip ZIP 字节
     * @return 解析结果
     */
    public static ParsedSkill parseZip(byte[] zip) {
        // 1. 校验整包：非空、大小、不含符号链接
        if (zip == null || zip.length == 0) {
            throw exception(SKILL_IMPORT_INVALID, "文件为空");
        }
        if (zip.length > ZIP_SIZE_MAX) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("压缩包不能超过 {} MB", ZIP_SIZE_MAX / 1024 / 1024));
        }
        validateNoSymlink(zip);

        // 2. 读取条目：去重、校验路径、按实际字节读取文本
        Map<String, byte[]> files = new LinkedHashMap<>();
        Set<String> directories = new LinkedHashSet<>();
        Set<String> seen = new HashSet<>();
        long total = 0; // 全部条目（含被忽略的元数据、目录）实际解压的字节数，不信任头信息声明的大小
        int count = 0;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (++count > ENTRY_COUNT_MAX) {
                    throw exception(SKILL_IMPORT_INVALID, StrUtil.format("条目数不能超过 {} 个", ENTRY_COUNT_MAX));
                }
                String path = normalizePath(entry.getName());
                // 无论是否保留，都按实际字节流式读取并计数：否则 getNextEntry/closeEntry 会不受限地解压被忽略的条目
                byte[] bytes = readEntry(in, path != null ? path : entry.getName(), FILE_SIZE_MAX);
                total += bytes.length;
                if (total > TOTAL_SIZE_MAX) {
                    throw exception(SKILL_IMPORT_INVALID, StrUtil.format("解压后合计不能超过 {} MB",
                            TOTAL_SIZE_MAX / 1024 / 1024));
                }
                if (path == null) { // 系统附带的元数据，例如 __MACOSX/、.DS_Store
                    continue;
                }
                if (!seen.add(path.toLowerCase(Locale.ROOT))) {
                    throw exception(SKILL_IMPORT_INVALID, StrUtil.format("存在重复的条目({})", path));
                }
                if (entry.isDirectory()) {
                    directories.add(path);
                    continue;
                }
                files.put(path, bytes);
            }
        } catch (IOException ex) {
            throw exception(SKILL_IMPORT_INVALID, "不是有效的 ZIP 文件，或文件已加密、损坏");
        }
        if (total > RATIO_CHECK_MIN_BYTES && total > (long) zip.length * COMPRESSION_RATIO_MAX) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("压缩比超过 {}:1，疑似压缩炸弹", COMPRESSION_RATIO_MAX));
        }
        if (files.isEmpty()) {
            throw exception(SKILL_IMPORT_INVALID, "压缩包内没有文件");
        }

        // 3. 去掉单一顶层目录的包裹
        String prefix = detectWrapperPrefix(files.keySet(), directories);
        Map<String, byte[]> relativeFiles = new LinkedHashMap<>();
        files.forEach((path, bytes) -> relativeFiles.put(strip(path, prefix), bytes));
        Set<String> relativeDirectories = new LinkedHashSet<>();
        for (String directory : directories) {
            String relative = strip(directory, prefix);
            if (StrUtil.isNotEmpty(relative)) {
                relativeDirectories.add(relative);
            }
        }

        // 4. 校验文本文件、SKILL.md，汇总目录
        return buildParsedSkill(relativeFiles, relativeDirectories, "解压后根级必须有 SKILL.md");
    }

    // ========== Git 仓库：解析 ==========

    /**
     * 判断文件是否为允许导入的类型，见 {@link #FILE_TYPES}
     *
     * @param path 文件路径
     * @return 是否允许
     */
    public static boolean isFileTypeSupported(String path) {
        return FILE_TYPES.contains(StrUtil.nullToEmpty(FileUtil.getSuffix(path)).toLowerCase(Locale.ROOT));
    }

    /**
     * 解析从 Git 仓库读出的技能文件：路径、数量、大小、文本、SKILL.md 的校验与 ZIP 包一致
     *
     * @param files 文件，key 为相对技能目录的路径；调用方已去掉类型不支持的文件
     * @return 解析结果
     */
    public static ParsedSkill parseFiles(Map<String, byte[]> files) {
        // 1. 校验路径、数量、大小
        Map<String, byte[]> validFiles = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        long total = 0;
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = normalizePath(entry.getKey());
            if (path == null) { // 系统附带的元数据，例如 .DS_Store
                continue;
            }
            if (validFiles.size() >= ENTRY_COUNT_MAX) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件数不能超过 {} 个", ENTRY_COUNT_MAX));
            }
            if (!seen.add(path.toLowerCase(Locale.ROOT))) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("存在仅大小写不同的路径({})", path));
            }
            if (entry.getValue().length > FILE_SIZE_MAX) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件({})不能超过 {} KB", path, FILE_SIZE_MAX / 1024));
            }
            total += entry.getValue().length;
            if (total > TOTAL_SIZE_MAX) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件合计不能超过 {} MB", TOTAL_SIZE_MAX / 1024 / 1024));
            }
            validFiles.put(path, entry.getValue());
        }

        // 2. 校验文本文件、SKILL.md，汇总目录
        return buildParsedSkill(validFiles, Collections.emptySet(), "该目录下必须有 SKILL.md");
    }

    /**
     * 校验 Git 仓库地址：只允许 http / https，不允许在地址里携带用户名、密码
     *
     * 与远程 MCP 的口径一致：允许访问内网的 Git 服务，不做地址分类限制
     *
     * @param url 仓库地址
     * @return 去掉首尾空白的地址
     */
    public static String validateGitUrl(String url) {
        String value = StrUtil.trimToEmpty(url);
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            throw exception(SKILL_IMPORT_INVALID, "仓库地址不正确：只支持 http / https 地址");
        }
        if (!StrUtil.equalsAnyIgnoreCase(uri.getScheme(), "http", "https")) {
            throw exception(SKILL_IMPORT_INVALID, "仓库地址只支持 http / https");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(SKILL_IMPORT_INVALID, "仓库地址缺少主机名");
        }
        if (uri.getRawUserInfo() != null) {
            throw exception(SKILL_IMPORT_INVALID, "仓库地址不允许携带用户名、密码，私有仓库请填写访问令牌");
        }
        return value;
    }

    /**
     * 规范化 Git 仓库里的子目录：去掉首尾的 /，拒绝反斜杠、.、..、空路径段
     *
     * @param directory 子目录；为空表示仓库根目录
     * @return 规范化后的子目录，不带首尾的 /；仓库根目录返回空串
     */
    public static String normalizeGitDirectory(String directory) {
        String value = StrUtil.trimToEmpty(directory);
        while (value.startsWith("/")) {
            value = value.substring(1);
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("\\")) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("子目录({})不正确：请使用 / 分隔", directory));
        }
        for (String segment : value.split("/", -1)) {
            if (StrUtil.isEmpty(segment) || StrUtil.equalsAny(segment, ".", "..")
                    || segment.chars().anyMatch(Character::isISOControl)) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("子目录({})不正确", directory));
            }
        }
        return value;
    }

    // ========== Git 仓库：拉取 ==========

    /**
     * 从 Git 仓库读出某个分支、某个目录下的技能文件，交给 {@link #parseFiles(Map)} 解析与校验
     *
     * @param url       仓库地址，只支持 http / https；填写访问令牌时只支持 https
     * @param branch    分支；为空时取仓库的默认分支
     * @param directory 子目录；为空表示仓库根目录
     * @param token     访问令牌；公开仓库为空
     * @return 拉取结果
     */
    public static GitFetchResult fetchGit(String url, String branch, String directory, String token) {
        // 1. 校验参数
        String remote = validateGitUrl(url);
        if (StrUtil.isNotBlank(token) && !StrUtil.startWithIgnoreCase(remote, "https://")) {
            throw exception(SKILL_IMPORT_INVALID, "填写访问令牌时仓库地址只支持 https，避免令牌被明文发送");
        }
        String skillDirectory = normalizeGitDirectory(directory);
        String branchName = StrUtil.trimToNull(branch);
        if (branchName != null && !Repository.isValidRefName(Constants.R_HEADS + branchName)) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("分支({})不正确", branchName));
        }
        CredentialsProvider credentials = StrUtil.isBlank(token) ? null
                : new UsernamePasswordCredentialsProvider(GIT_TOKEN_USERNAME, token.trim());

        // 2. 拉取到临时目录，读完即删
        Path tempDirectory = null;
        GitLimitMonitor monitor = null;
        try {
            // 2.1 先列出远端的分支：确认可以访问、分支存在；没有填分支时取默认分支
            Map<String, Ref> remoteRefs = Git.lsRemoteRepository().setRemote(remote).setHeads(false).setTags(false)
                    .setCredentialsProvider(credentials).setTimeout(GIT_IO_TIMEOUT_SECONDS).callAsMap();
            String ref = resolveGitBranchRef(remoteRefs, branchName);
            // 2.2 克隆这一个分支：JGit 5.13 不支持浅克隆（setDepth），拉取该分支的完整历史
            tempDirectory = Files.createTempDirectory("ai-skill-git-");
            monitor = new GitLimitMonitor(tempDirectory, System.currentTimeMillis() + GIT_FETCH_TIMEOUT_MILLIS);
            try (Git git = Git.cloneRepository().setURI(remote).setDirectory(tempDirectory.toFile()).setBare(true)
                    .setBranch(ref).setBranchesToClone(Collections.singletonList(ref)).setCloneAllBranches(false)
                    .setNoTags().setCredentialsProvider(credentials).setTimeout(GIT_IO_TIMEOUT_SECONDS)
                    .setProgressMonitor(monitor).call()) {
                // 2.3 从对象库读出目录下的文件
                return readGitFiles(git.getRepository(), ref, skillDirectory);
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            String reason = monitor != null && monitor.reason != null ? monitor.reason : buildGitFailReason(e);
            // 远端的报错可能带有地址里的信息，访问令牌再做一次替换后才写日志
            log.warn("[fetchGit][仓库({}) 分支({}) 子目录({}) 拉取失败，原因({})]", AiMcpUtils.maskUrl(remote), branchName,
                    skillDirectory, AiSanitizerUtils.redactSecrets(String.valueOf(e),
                            StrUtil.isBlank(token) ? Collections.emptyList() : Collections.singletonList(token.trim())));
            throw exception(SKILL_IMPORT_INVALID, reason);
        } finally {
            if (tempDirectory != null) {
                FileUtil.del(tempDirectory);
            }
        }
    }

    /**
     * 确定要拉取的分支：填了分支时必须存在；没有填时取远端 HEAD 指向的分支，取不到时依次尝试 main、master
     *
     * @param remoteRefs 远端的引用，key 为引用全名
     * @param branchName 分支名；为空表示没有填
     * @return 分支的引用全名，例如 refs/heads/main
     */
    static String resolveGitBranchRef(Map<String, Ref> remoteRefs, String branchName) {
        // 情况一：填了分支
        if (branchName != null) {
            String ref = Constants.R_HEADS + branchName;
            if (!remoteRefs.containsKey(ref)) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("分支({})不存在", branchName));
            }
            return ref;
        }
        // 情况二：没有填，取默认分支
        Ref head = remoteRefs.get(Constants.HEAD);
        if (head != null && head.isSymbolic() && remoteRefs.containsKey(head.getTarget().getName())) {
            return head.getTarget().getName();
        }
        for (String name : new String[]{"main", "master"}) {
            if (remoteRefs.containsKey(Constants.R_HEADS + name)) {
                return Constants.R_HEADS + name;
            }
        }
        throw exception(SKILL_IMPORT_INVALID, "没有找到仓库的默认分支，请填写分支");
    }

    /**
     * 从对象库读出目录下的文件：不检出到工作区
     *
     * @param repository 仓库
     * @param ref        分支的引用全名
     * @param directory  子目录；空串表示仓库根目录
     * @return 拉取结果
     */
    static GitFetchResult readGitFiles(Repository repository, String ref, String directory) throws IOException {
        ObjectId commitId = repository.resolve(ref + "^{commit}");
        if (commitId == null) {
            throw exception(SKILL_IMPORT_INVALID, "分支上没有提交");
        }
        Map<String, byte[]> files = new LinkedHashMap<>();
        List<String> skippedPaths = new ArrayList<>();
        int skippedCount = 0;
        try (RevWalk revWalk = new RevWalk(repository); ObjectReader reader = repository.newObjectReader()) {
            // 1. 定位目录
            RevTree tree = revWalk.parseCommit(commitId).getTree();
            ObjectId treeId = tree;
            if (StrUtil.isNotEmpty(directory)) {
                try (TreeWalk directoryWalk = TreeWalk.forPath(reader, directory, tree)) {
                    if (directoryWalk == null || directoryWalk.getFileMode(0).getObjectType() != Constants.OBJ_TREE) {
                        throw exception(SKILL_IMPORT_INVALID, StrUtil.format("子目录({})不存在", directory));
                    }
                    treeId = directoryWalk.getObjectId(0);
                }
            }

            // 2. 逐个读取文件
            try (TreeWalk walk = new TreeWalk(reader)) {
                walk.addTree(treeId);
                walk.setRecursive(true);
                while (walk.next()) {
                    String path = walk.getPathString();
                    // 2.1 以 . 开头的文件、目录是仓库自身的配置（.gitignore、.github/），不属于技能，也不计入跳过
                    if (isGitHiddenPath(path)) {
                        continue;
                    }
                    // 2.2 符号链接、子模块、类型不支持的文件：跳过并记下来
                    boolean file = (walk.getFileMode(0).getBits() & FileMode.TYPE_MASK) == FileMode.TYPE_FILE;
                    if (!file || !isFileTypeSupported(path)) {
                        skippedCount++;
                        if (skippedPaths.size() < GIT_SKIPPED_PATH_MAX) {
                            skippedPaths.add(path);
                        }
                        continue;
                    }
                    // 2.3 读取内容：数量、大小先校验，不把超限的文件读进内存
                    if (files.size() >= ENTRY_COUNT_MAX) {
                        throw exception(SKILL_IMPORT_INVALID,
                                StrUtil.format("文件数不能超过 {} 个，请填写技能所在的子目录", ENTRY_COUNT_MAX));
                    }
                    ObjectLoader loader = reader.open(walk.getObjectId(0), Constants.OBJ_BLOB);
                    if (loader.getSize() > FILE_SIZE_MAX) {
                        throw exception(SKILL_IMPORT_INVALID,
                                StrUtil.format("文件({})不能超过 {} KB", path, FILE_SIZE_MAX / 1024));
                    }
                    files.put(path, loader.getBytes(FILE_SIZE_MAX));
                }
            }
        }
        return new GitFetchResult(files, skippedCount, skippedPaths);
    }

    /**
     * 路径里是否有以 . 开头的段
     */
    private static boolean isGitHiddenPath(String path) {
        return path.startsWith(".") || path.contains("/.");
    }

    /**
     * 把拉取失败归类成给用户看的原因：不回显远端的原始报错
     */
    static String buildGitFailReason(Throwable e) {
        // 1. 网络层的原因，沿着 cause 找
        for (Throwable cause = e; cause != null && cause != cause.getCause(); cause = cause.getCause()) {
            if (cause instanceof UnknownHostException) {
                return "无法解析仓库地址的主机名";
            }
            if (cause instanceof SocketTimeoutException) {
                return "连接仓库超时";
            }
            if (cause instanceof ConnectException) {
                return "无法连接仓库地址";
            }
        }
        // 2. Git 传输层的原因，按 JGit 的固定文案识别
        String message = StrUtil.nullToEmpty(e.getMessage());
        if (StrUtil.containsAnyIgnoreCase(message, "not authorized", "Authentication is required",
                "authentication not supported")) {
            return "没有权限访问仓库：仓库不存在、是私有仓库，或访问令牌不正确";
        }
        if (StrUtil.containsIgnoreCase(message, "not found")) {
            return "仓库不存在，或没有权限访问";
        }
        return "拉取仓库失败，请检查仓库地址、分支与访问令牌";
    }

    /**
     * 拉取过程的限制：超过总耗时、或下载到本地的体积超过上限时取消
     */
    @RequiredArgsConstructor
    private static class GitLimitMonitor extends EmptyProgressMonitor {

        /**
         * 拉取的临时目录：统计它的体积作为已下载的字节数
         */
        private final Path directory;
        /**
         * 截止时间，单位：毫秒时间戳
         */
        private final long deadline;
        /**
         * 上一次检查下载体积的时间，单位：毫秒时间戳
         */
        private long lastCheckTime;
        /**
         * 取消的原因；没有取消时为 null
         */
        private volatile String reason;

        @Override
        public boolean isCancelled() {
            if (reason != null) {
                return true;
            }
            long now = System.currentTimeMillis();
            if (now > deadline) {
                reason = StrUtil.format("拉取仓库超过 {} 秒，已取消", GIT_FETCH_TIMEOUT_MILLIS / 1000);
                return true;
            }
            if (now - lastCheckTime < GIT_SIZE_CHECK_INTERVAL_MILLIS) {
                return false;
            }
            lastCheckTime = now;
            if (sizeOf(directory) > GIT_DOWNLOAD_SIZE_MAX) {
                reason = StrUtil.format("仓库超过 {} MB，已取消", GIT_DOWNLOAD_SIZE_MAX / 1024 / 1024);
                return true;
            }
            return false;
        }

        /**
         * 目录下全部文件的字节数；拉取过程中文件会被改名、删除，读不到的忽略
         */
        private static long sizeOf(Path directory) {
            long[] size = {0};
            try {
                Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        size[0] += attrs.size();
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }

                });
            } catch (IOException ignored) {
                // 统计不出来时按已统计到的算
            }
            return size[0];
        }

    }

    // ========== 公共 ==========

    /**
     * 校验文本文件与 SKILL.md，汇总目录，得到解析结果
     *
     * @param files          文件，key 为相对技能根目录的路径，已校验路径、大小
     * @param directories    显式的目录路径
     * @param skillMdMissing 根级没有 SKILL.md 时的提示
     * @return 解析结果
     */
    private static ParsedSkill buildParsedSkill(Map<String, byte[]> files, Set<String> directories,
                                                String skillMdMissing) {
        // 1. 校验文本文件、SKILL.md
        List<ParsedFile> parsedFiles = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = entry.getKey();
            if (!isFileTypeSupported(path)) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件({})类型不支持，只允许 {} 文本文件", path,
                        String.join("、", FILE_TYPES)));
            }
            parsedFiles.add(new ParsedFile(path, decodeUtf8(path, entry.getValue())));
        }
        parsedFiles.sort(Comparator.comparing(ParsedFile::path));
        ParsedFile skillFile = parsedFiles.stream().filter(file -> AiSkillFileDO.NAME_SKILL.equals(file.path()))
                .findFirst().orElseThrow(() -> exception(SKILL_IMPORT_INVALID, skillMdMissing));
        Map<String, String> frontmatter = parseFrontmatter(skillFile.content());
        String name = StrUtil.trim(frontmatter.get("name"));
        if (StrUtil.isBlank(name) || name.length() > SKILL_NAME_MAX_LENGTH
                || !NAME_PATTERN.matcher(name).matches()) {
            throw exception(SKILL_IMPORT_INVALID, "SKILL.md 头信息的 name 仅支持英文字母、数字、中划线，且不超过 100 个字符");
        }
        String description = validateFrontmatter(name, skillFile.content());
        // 版本只作文本标记：没有写、或过长时不取
        String version = StrUtil.trim(frontmatter.get("version"));
        if (StrUtil.isBlank(version) || version.length() > VERSION_MAX_LENGTH) {
            version = null;
        }

        // 2. 汇总目录：显式目录 + 显式目录与文件的各级上级目录，按层级由浅到深；只有空目录 a/b/ 时也要补齐 a
        Set<String> allDirectories = new TreeSet<>(Comparator.comparingInt((String p) -> StrUtil.count(p, '/'))
                .thenComparing(Comparator.naturalOrder()));
        allDirectories.addAll(directories);
        List<String> paths = new ArrayList<>(directories);
        paths.addAll(convertList(parsedFiles, ParsedFile::path));
        for (String path : paths) {
            int index = path.lastIndexOf('/');
            while (index > 0) {
                allDirectories.add(path.substring(0, index));
                index = path.lastIndexOf('/', index - 1);
            }
        }
        validateNameNotPadded(allDirectories, parsedFiles);
        validateNoConflict(allDirectories, parsedFiles);
        return new ParsedSkill(name, description, version, new ArrayList<>(allDirectories), parsedFiles);
    }

    /**
     * 校验文件、目录名称首尾没有空白：在线新建会去掉名称首尾空白，read_skill 也会去掉路径首尾空白，带空白入库后读不到
     *
     * 每一级目录都在 directories 中，所以只需检查每个路径的最后一段；包裹目录已去掉，不参与检查
     *
     * @param directories 目录路径，已补齐各级上级目录
     * @param files       文件
     */
    private static void validateNameNotPadded(Set<String> directories, List<ParsedFile> files) {
        List<String> paths = new ArrayList<>(directories);
        paths.addAll(convertList(files, ParsedFile::path));
        for (String path : paths) {
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (ObjUtil.notEqual(name, StrUtil.trim(name))) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("路径({})不合法：文件、目录名称首尾不能有空白", path));
            }
        }
    }

    /**
     * 校验文件与目录之间没有冲突：同一路径既是文件又是目录、路径仅大小写不同（含固定目录 scripts、reference）
     *
     * @param directories 目录路径
     * @param files       文件
     */
    private static void validateNoConflict(Set<String> directories, List<ParsedFile> files) {
        // 依次检查固定目录、目录、文件；与已出现的路径忽略大小写比较
        Set<String> filePaths = convertSet(files, ParsedFile::path);
        List<String> paths = new ArrayList<>(Arrays.asList(DIRECTORY_NAME_SCRIPTS, DIRECTORY_NAME_REFERENCE));
        paths.addAll(directories);
        paths.addAll(convertList(files, ParsedFile::path));
        Map<String, String> pathMap = new HashMap<>(); // 小写路径 -> 原路径
        for (String path : paths) {
            String exists = pathMap.putIfAbsent(path.toLowerCase(Locale.ROOT), path);
            if (exists == null) {
                continue;
            }
            // 情况一：仅大小写不同
            if (!exists.equals(path)) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("路径({})与({})仅大小写不同", path, exists));
            }
            // 情况二：完全相同。固定目录与显式目录相同属于正常情况；同一路径既是文件又是目录需要拒绝
            if (directories.contains(path) && filePaths.contains(path)) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件与目录同名({})", path));
            }
        }
    }

    /**
     * 规范化条目路径：拒绝绝对路径、反斜杠、盘符、控制字符、.、..、空路径段，层级与段长度受限
     *
     * 不使用 Hutool FileUtil.normalize：它会解析 .. 等路径段，这里需要直接拒绝
     *
     * @param rawName ZIP 条目名称
     * @return 规范化后的路径，目录不带结尾的 /；系统附带的元数据返回 null
     */
    static String normalizePath(String rawName) {
        // 1. 忽略 macOS 压缩时附带的 __MACOSX 目录
        String name = StrUtil.nullToEmpty(rawName);
        if (name.startsWith("__MACOSX/") || name.equals("__MACOSX")) {
            return null;
        }

        // 2. 校验整体：只能使用相对路径
        String path = StrUtil.removeSuffix(name, "/");
        if (StrUtil.isEmpty(path) || path.startsWith("/") || path.contains("\\")) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("条目路径({})不合法：只能使用相对路径", name));
        }

        // 3. 校验路径段：盘符、层级、空段、.、..、控制字符、长度
        String[] segments = path.split("/", -1);
        if (DRIVE_PATTERN.matcher(segments[0]).matches()) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("条目路径({})不合法：不能使用盘符", name));
        }
        if (segments.length > DEPTH_MAX) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("目录层级不能超过 {} 层", DEPTH_MAX));
        }
        for (String segment : segments) {
            if (StrUtil.isEmpty(segment) || StrUtil.equalsAny(segment, ".", "..")
                    || segment.chars().anyMatch(Character::isISOControl)
                    || segment.length() > NAME_MAX_LENGTH) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("条目路径({})不合法", name));
            }
        }

        // 4. 忽略 macOS 的 .DS_Store 文件
        if (".DS_Store".equals(segments[segments.length - 1])) {
            return null;
        }
        return path;
    }

    /**
     * 判断所有文件、显式目录是否被同一个顶层目录包裹，例如 pkg/SKILL.md、pkg/reference/guide.md、pkg/empty/
     *
     * 根级有任一文件（包括 SKILL.md）、或有其它顶层目录（例如空目录 other/）时不去包裹
     *
     * @param files       文件路径
     * @param directories 显式目录路径
     * @return 需要去掉的前缀（含结尾的 /）；无需去掉时返回空串
     */
    private static String detectWrapperPrefix(Collection<String> files, Collection<String> directories) {
        if (CollUtil.contains(files, path -> !path.contains("/"))) {
            return "";
        }
        Set<String> tops = convertSet(CollUtil.union(files, directories), path -> StrUtil.subBefore(path, '/', false));
        return tops.size() == 1 ? CollUtil.getFirst(tops) + "/" : "";
    }

    /**
     * 去掉包裹目录的前缀；包裹目录自身返回空串
     *
     * @param path   原路径
     * @param prefix {@link #detectWrapperPrefix(Collection, Collection)} 返回的前缀
     * @return 相对技能根目录的路径
     */
    private static String strip(String path, String prefix) {
        if (StrUtil.isNotEmpty(prefix) && path.equals(StrUtil.removeSuffix(prefix, "/"))) {
            return "";
        }
        return StrUtil.removePrefix(path, prefix);
    }

    /**
     * 按实际解压字节读取条目，超过单文件上限立即失败
     */
    private static byte[] readEntry(ZipInputStream in, String path, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > max) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件({})不能超过 {} KB", path, max / 1024));
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /**
     * 按 UTF-8 严格解码文本文件
     *
     * 不使用 Hutool StrUtil.utf8Str：它会把非法字节替换为 �，无法识别非 UTF-8、二进制文件
     *
     * @param path  文件路径，用于错误提示
     * @param bytes 文件字节
     * @return 文本内容
     */
    private static String decodeUtf8(String path, byte[] bytes) {
        try {
            // 1. 非法的 UTF-8 字节直接报错，不做替换
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            // 2. 含有空字符时，视为二进制文件
            if (text.indexOf('\0') >= 0) {
                throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件({})不是文本文件", path));
            }
            return text;
        } catch (CharacterCodingException ex) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("文件({})不是 UTF-8 编码", path));
        }
    }

    /**
     * 读取 ZIP 中央目录，拒绝符号链接（Unix 模式为 0120000）
     *
     * ZipInputStream 读不到条目的文件属性，所以直接按 ZIP 格式解析中央目录
     *
     * @param zip ZIP 字节
     */
    static void validateNoSymlink(byte[] zip) {
        // 1. 从末尾向前查找中央目录结束记录（EOCD），其后最多跟 65535 字节的注释
        int eocd = -1;
        for (int i = zip.length - 22; i >= Math.max(0, zip.length - 22 - 0xFFFF); i--) {
            if (readInt(zip, i) == 0x06054b50L) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) {
            throw exception(SKILL_IMPORT_INVALID, "不是有效的 ZIP 文件");
        }

        // 2. 遍历中央目录的每个条目：Unix 创建（hostOs = 3）且文件类型为符号链接时拒绝
        int total = readShort(zip, eocd + 10);
        int position = (int) readInt(zip, eocd + 16);
        for (int i = 0; i < total; i++) {
            if (position < 0 || position + 46 > zip.length || readInt(zip, position) != 0x02014b50L) {
                throw exception(SKILL_IMPORT_INVALID, "不是有效的 ZIP 文件");
            }
            int hostOs = readShort(zip, position + 4) >>> 8;
            long externalAttributes = readInt(zip, position + 38);
            if (hostOs == 3 && (((externalAttributes >>> 16) & 0xF000) == 0xA000)) {
                throw exception(SKILL_IMPORT_INVALID, "压缩包不能包含符号链接");
            }
            position += 46 + readShort(zip, position + 28) + readShort(zip, position + 30) + readShort(zip, position + 32);
        }
    }

    /**
     * 读取小端序的无符号 2 字节整数
     */
    private static int readShort(byte[] bytes, int offset) {
        return Short.toUnsignedInt(ByteUtil.bytesToShort(bytes, offset, ByteOrder.LITTLE_ENDIAN));
    }

    /**
     * 读取小端序的无符号 4 字节整数
     */
    private static long readInt(byte[] bytes, int offset) {
        return Integer.toUnsignedLong(ByteUtil.bytesToInt(bytes, offset, ByteOrder.LITTLE_ENDIAN));
    }

}
