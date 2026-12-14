package cn.iocoder.yudao.module.ai1.service.skill;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.util.AiMcpUtils;
import cn.iocoder.yudao.module.ai1.util.AiSanitizerUtils;
import cn.iocoder.yudao.module.ai1.util.AiSkillUtils;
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
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SKILL_IMPORT_INVALID;

// TODO @AI：这个可以融合到 Utils 里么？不要放在 service 包里；
/**
 * AI 技能的 Git 客户端：一次性读出仓库某个分支、某个目录下的文件，不保留仓库，不做持续同步
 *
 * 1. 只拉取指定分支最新的一次提交（浅克隆、裸仓库、不拉标签），不检出到工作区：
 *    文件直接从对象库读取，不会在磁盘上落地符号链接，也不会触发检出阶段的过滤器
 * 2. 只允许 http / https 地址；填写访问令牌时只允许 https，避免明文发送；访问令牌只用于本次拉取，不保存、不写日志
 * 3. 限制总耗时与下载体积；失败时只返回归类后的原因，不回显远端的原始报错
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSkillGitClient {

    /**
     * 单次网络读写的超时，单位：秒
     */
    private static final int IO_TIMEOUT_SECONDS = 30;
    /**
     * 一次拉取的最长耗时，单位：毫秒
     */
    private static final long FETCH_TIMEOUT_MILLIS = 120_000L;
    /**
     * 一次拉取下载到本地的最大字节数：100 MB。浅克隆仍会带上整个仓库最新一次提交的全部文件
     */
    private static final long DOWNLOAD_SIZE_MAX = 100L * 1024 * 1024;
    /**
     * 检查下载体积的最小间隔，单位：毫秒
     */
    private static final long SIZE_CHECK_INTERVAL_MILLIS = 500L;
    /**
     * 返回给用户的「没有导入的文件」最多列出的条数
     */
    private static final int SKIPPED_PATH_MAX = 50;
    /**
     * 使用访问令牌时的用户名：GitHub、GitLab、Gitee 的个人访问令牌都接受
     */
    private static final String TOKEN_USERNAME = "oauth2";

    /**
     * 拉取结果
     */
    @Value
    @Accessors(fluent = true)
    public static class FetchResult {

        /**
         * 文件，key 为相对技能目录的路径；只包含允许导入的类型
         */
        Map<String, byte[]> files;
        /**
         * 没有导入的文件数量：类型不支持、符号链接、子模块
         */
        int skippedCount;
        /**
         * 没有导入的文件路径，最多 {@link #SKIPPED_PATH_MAX} 条
         */
        List<String> skippedPaths;

    }

    /**
     * 读出仓库某个分支、某个目录下的技能文件
     *
     * @param url       仓库地址，只支持 http / https；填写访问令牌时只支持 https
     * @param branch    分支；为空时取仓库的默认分支
     * @param directory 子目录；为空表示仓库根目录
     * @param token     访问令牌；公开仓库为空
     * @return 拉取结果
     */
    public FetchResult fetch(String url, String branch, String directory, String token) {
        // 1. 校验参数
        String remote = AiSkillUtils.validateGitUrl(url);
        if (StrUtil.isNotBlank(token) && !StrUtil.startWithIgnoreCase(remote, "https://")) {
            throw exception(SKILL_IMPORT_INVALID, "填写访问令牌时仓库地址只支持 https，避免令牌被明文发送");
        }
        String skillDirectory = AiSkillUtils.normalizeGitDirectory(directory);
        String branchName = StrUtil.trimToNull(branch);
        if (branchName != null && !Repository.isValidRefName(Constants.R_HEADS + branchName)) {
            throw exception(SKILL_IMPORT_INVALID, StrUtil.format("分支({})不正确", branchName));
        }
        CredentialsProvider credentials = StrUtil.isBlank(token) ? null
                : new UsernamePasswordCredentialsProvider(TOKEN_USERNAME, token.trim());

        // 2. 拉取到临时目录，读完即删
        Path tempDirectory = null;
        LimitMonitor monitor = null;
        try {
            // 2.1 先列出远端的分支：确认可以访问、分支存在；没有填分支时取默认分支
            Map<String, Ref> remoteRefs = Git.lsRemoteRepository().setRemote(remote).setHeads(false).setTags(false)
                    .setCredentialsProvider(credentials).setTimeout(IO_TIMEOUT_SECONDS).callAsMap();
            String ref = resolveBranchRef(remoteRefs, branchName);
            // 2.2 浅克隆这一个分支的最新一次提交
            tempDirectory = Files.createTempDirectory("ai1-skill-git-");
            monitor = new LimitMonitor(tempDirectory, System.currentTimeMillis() + FETCH_TIMEOUT_MILLIS);
            try (Git git = Git.cloneRepository().setURI(remote).setDirectory(tempDirectory.toFile()).setBare(true)
                    .setBranch(ref).setBranchesToClone(Collections.singletonList(ref)).setCloneAllBranches(false)
                    .setDepth(1).setNoTags().setCredentialsProvider(credentials).setTimeout(IO_TIMEOUT_SECONDS)
                    .setProgressMonitor(monitor).call()) {
                // 2.3 从对象库读出目录下的文件
                return readFiles(git.getRepository(), ref, skillDirectory);
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            String reason = monitor != null && monitor.reason != null ? monitor.reason : buildFailReason(e);
            // 远端的报错可能带有地址里的信息，访问令牌再做一次替换后才写日志
            log.warn("[fetch][仓库({}) 分支({}) 子目录({}) 拉取失败：{}]", AiMcpUtils.maskUrl(remote), branchName,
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
    static String resolveBranchRef(Map<String, Ref> remoteRefs, String branchName) {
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
    static FetchResult readFiles(Repository repository, String ref, String directory) throws IOException {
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
                    if (isHidden(path)) {
                        continue;
                    }
                    // 2.2 符号链接、子模块、类型不支持的文件：跳过并记下来
                    boolean file = (walk.getFileMode(0).getBits() & FileMode.TYPE_MASK) == FileMode.TYPE_FILE;
                    if (!file || !AiSkillUtils.isFileTypeSupported(path)) {
                        skippedCount++;
                        if (skippedPaths.size() < SKIPPED_PATH_MAX) {
                            skippedPaths.add(path);
                        }
                        continue;
                    }
                    // 2.3 读取内容：数量、大小先校验，不把超限的文件读进内存
                    if (files.size() >= AiSkillUtils.ENTRY_COUNT_MAX) {
                        throw exception(SKILL_IMPORT_INVALID,
                                StrUtil.format("文件数不能超过 {} 个，请填写技能所在的子目录", AiSkillUtils.ENTRY_COUNT_MAX));
                    }
                    ObjectLoader loader = reader.open(walk.getObjectId(0), Constants.OBJ_BLOB);
                    if (loader.getSize() > AiSkillUtils.FILE_SIZE_MAX) {
                        throw exception(SKILL_IMPORT_INVALID,
                                StrUtil.format("文件({})不能超过 {} KB", path, AiSkillUtils.FILE_SIZE_MAX / 1024));
                    }
                    files.put(path, loader.getBytes(AiSkillUtils.FILE_SIZE_MAX));
                }
            }
        }
        return new FetchResult(files, skippedCount, skippedPaths);
    }

    /**
     * 路径里是否有以 . 开头的段
     */
    private static boolean isHidden(String path) {
        return path.startsWith(".") || path.contains("/.");
    }

    /**
     * 把拉取失败归类成给用户看的原因：不回显远端的原始报错
     */
    static String buildFailReason(Throwable e) {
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
    // TODO @AI：属性注释；lombok 简化？
    private static class LimitMonitor extends EmptyProgressMonitor {

        private final Path directory;
        private final long deadline;
        /**
         * 上一次检查下载体积的时间
         */
        private long lastCheckTime;
        /**
         * 取消的原因；没有取消时为 null
         */
        private volatile String reason;

        LimitMonitor(Path directory, long deadline) {
            this.directory = directory;
            this.deadline = deadline;
        }

        @Override
        public boolean isCancelled() {
            if (reason != null) {
                return true;
            }
            long now = System.currentTimeMillis();
            if (now > deadline) {
                reason = StrUtil.format("拉取仓库超过 {} 秒，已取消", FETCH_TIMEOUT_MILLIS / 1000);
                return true;
            }
            if (now - lastCheckTime < SIZE_CHECK_INTERVAL_MILLIS) {
                return false;
            }
            lastCheckTime = now;
            if (sizeOf(directory) > DOWNLOAD_SIZE_MAX) {
                reason = StrUtil.format("仓库超过 {} MB，已取消", DOWNLOAD_SIZE_MAX / 1024 / 1024);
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
                Files.walkFileTree(directory, new SimpleFileVisitor<>() {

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

}
