package cn.iocoder.yudao;

import cn.hutool.core.io.FileTypeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.io.File.separator;

/**
 * 项目修改器，一键替换 Maven 的 groupId、artifactId，项目的 package 等
 * <p>
 * 通过修改 groupIdNew、artifactIdNew、projectBaseDirNew 三个变量
 *
 * @author 芋道源码
 */
@Slf4j
public class ProjectReactor {

    /**
     * 原 Maven groupId
     */
    private static final String GROUP_ID = "cn.iocoder.boot";
    /**
     * 原 Maven artifactId
     */
    private static final String ARTIFACT_ID = "yudao";
    /**
     * 原基础包名
     */
    private static final String PACKAGE_NAME = "cn.iocoder.yudao";
    /**
     * 原项目标题
     */
    private static final String TITLE = "芋道管理系统";

    /**
     * 白名单文件，不进行重写，避免出问题
     */
    private static final Set<String> WHITE_FILE_TYPES = SetUtils.asSet("gif", "jpg", "svg", "png", // 图片
            "eot", "woff2", "ttf", "woff",  // 字体
            "xdb"); // IP 库

    /**
     * POM 中不进行重写的内容：芋道 Milo、芋道 Spring AI Agent Utils 是发布到 Maven 仓库的外部制品，改写坐标后将无法下载
     *
     * 1. 坐标：同一元素的直接子元素 groupId、artifactId
     *   1.1 cn.iocoder.boot:yudao-milo[-jdk8]-{bom,sdk-client,sdk-server}
     *   1.2 cn.iocoder.spring-ai:yudao-spring-ai-agent-utils[-bom,-docker-cli]
     * 2. yudao-milo.version、yudao-spring-ai-agent-utils.version 属性的声明及其引用
     */
    private static final Map<String, Set<String>> POM_KEEP_ARTIFACT_IDS = MapUtil.<String, Set<String>>builder(
            GROUP_ID, SetUtils.asSet(
                    "yudao-milo-bom", "yudao-milo-sdk-client", "yudao-milo-sdk-server",
                    "yudao-milo-jdk8-bom", "yudao-milo-jdk8-sdk-client", "yudao-milo-jdk8-sdk-server"))
            .put("cn.iocoder.spring-ai", SetUtils.asSet(
                    "yudao-spring-ai-agent-utils", "yudao-spring-ai-agent-utils-bom", "yudao-spring-ai-agent-utils-docker-cli"))
            .build();
    /**
     * POM 中不参与替换的版本与依赖
     */
    private static final Pattern POM_KEEP_VERSION = Pattern.compile(
            "</?(?:yudao-milo|yudao-spring-ai-agent-utils)\\.version\\s*>|\\$\\{(?:yudao-milo|yudao-spring-ai-agent-utils)\\.version}");
    /**
     * POM 中的注释
     */
    private static final Pattern POM_COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern POM_TAG = Pattern.compile("<(/?)([\\w.-]+)[^>]*?(/?)>"); // 1：结束标签；2：标签名；3：自闭合
    /**
     * 不参与替换内容的占位符；参数为序号
     */
    private static final String POM_KEEP_PLACEHOLDER = "__PROJECT_REACTOR_KEEP_%d__";

    /**
     * artifactId 的匹配：1：与 `_` 相连；2：后接大写字母；3：首字母大写；都不是：其它
     */
    private static final Pattern ARTIFACT_ID_PATTERN = Pattern.compile(String.format("((?<=_)%1$s|%1$s(?=_))|(%1$s(?=[A-Z]))|(%2$s)|%1$s",
            ARTIFACT_ID, StrUtil.upperFirst(ARTIFACT_ID)));

    public static void main(String[] args) {
        long start = System.currentTimeMillis();
        String projectBaseDir = getProjectBaseDir();
        log.info("[main][原项目路径地址({})]", projectBaseDir);

        // ========== 配置，需要你手动修改 ==========
        String groupIdNew = "cn.star.gg";
        String artifactIdNew = "star";
        String packageNameNew = "cn.start.pp";
        String titleNew = "土豆管理系统";
        String projectBaseDirNew = projectBaseDir + "-new"; // 一键改名后，“新”项目所在的目录
        log.info("[main][检测新项目目录({}) 是否存在]", projectBaseDirNew);
        if (FileUtil.exist(projectBaseDirNew)) {
            log.error("[main][新项目目录检测({}) 已存在，请更改新的目录！程序退出]", projectBaseDirNew);
            return;
        }
        // 如果新目录中存在 PACKAGE_NAME，ARTIFACT_ID 等关键字，路径会被替换，导致生成的文件不在预期目录
        if (StrUtil.containsAny(projectBaseDirNew, PACKAGE_NAME, ARTIFACT_ID, StrUtil.upperFirst(ARTIFACT_ID))) {
            log.error("[main][新项目目录 projectBaseDirNew({}) 存在冲突名称({}) 或者({})，请更改新的目录！程序退出]",
                    projectBaseDirNew, PACKAGE_NAME, ARTIFACT_ID);
            return;
        }
        log.info("[main][完成新项目目录检测，新项目路径地址({})]", projectBaseDirNew);
        // 获得需要复制的文件
        log.info("[main][开始获得需要重写的文件，预计需要 10-20 秒]");
        Collection<File> files = listFiles(projectBaseDir);
        log.info("[main][需要重写的文件数量({})，预计需要 15-30 秒]", files.size());
        // 写入文件
        files.forEach(file -> {
            // 如果是白名单的文件类型，不进行重写，直接拷贝
            String fileType = getFileType(file);
            if (WHITE_FILE_TYPES.contains(fileType)) {
                copyFile(file, projectBaseDir, projectBaseDirNew, packageNameNew, artifactIdNew);
                return;
            }
            // 如果非白名单的文件类型，重写内容，在生成文件
            String content = replaceFileContent(file, groupIdNew, artifactIdNew, packageNameNew, titleNew);
            writeFile(file, content, projectBaseDir, projectBaseDirNew, packageNameNew, artifactIdNew);
        });
        log.info("[main][重写完成，共耗时({}) 秒]", (System.currentTimeMillis() - start) / 1000);
    }

    private static String getProjectBaseDir() {
        String baseDir = System.getProperty("user.dir");
        if (StrUtil.isEmpty(baseDir)) {
            throw new NullPointerException("项目基础路径不存在");
        }
        return baseDir;
    }

    private static Collection<File> listFiles(String projectBaseDir) {
        Collection<File> files = FileUtil.loopFiles(projectBaseDir);
        // 移除 IDEA、Git 自身的文件、Node 编译出来的文件
        files = files.stream()
                .filter(file -> !file.getPath().contains(separator + "target" + separator)
                        && !file.getPath().contains(separator + "node_modules" + separator)
                        && !file.getPath().contains(separator + ".idea" + separator)
                        && !file.getPath().contains(separator + ".git" + separator)
                        && !file.getPath().contains(separator + "dist" + separator)
                        && !file.getPath().contains(".iml")
                        && !file.getPath().contains(".html.gz"))
                .collect(Collectors.toList());
        return files;
    }

    private static String replaceFileContent(File file, String groupIdNew,
                                             String artifactIdNew, String packageNameNew,
                                             String titleNew) {
        String content = FileUtil.readString(file, StandardCharsets.UTF_8);
        // 如果是白名单的文件类型，不进行重写
        String fileType = getFileType(file);
        if (WHITE_FILE_TYPES.contains(fileType)) {
            return content;
        }
        // 如果是 POM 文件，先用占位符保护不需要重写的内容
        List<String> keeps = new ArrayList<>();
        if ("pom.xml".equals(file.getName())) {
            content = keepPomCoordinates(content, keeps);
            content = keepPomContent(content, POM_KEEP_VERSION, keeps);
        }
        // 执行文件内容都重写
        content = content.replaceAll(GROUP_ID, groupIdNew)
                .replaceAll(PACKAGE_NAME, packageNameNew);
        content = replaceArtifactId(content, artifactIdNew) // 必须放在最后替换，因为 ARTIFACT_ID 太短！
                .replaceAll(TITLE, titleNew);
        // 还原被保护的内容
        for (int i = 0; i < keeps.size(); i++) {
            content = content.replace(String.format(POM_KEEP_PLACEHOLDER, i), keeps.get(i));
        }
        return content;
    }

    /**
     * 替换 artifactId
     *
     * artifactIdNew 可以带中划线（如 my-project）：Maven 坐标、目录、配置前缀保留中划线；
     * 与 `_` 相连的表名、主键名等转为下划线（my_project），类名、变量名转为驼峰（MyProject、myProject），保证仍是合法标识符
     */
    private static String replaceArtifactId(String content, String artifactIdNew) {
        // 一次匹配完成替换：artifactIdNew 含原词（如 my-yudao、yudao-app）时，替换结果不会被再次替换
        String camelCase = StrUtil.toCamelCase(artifactIdNew, '-');
        return ReUtil.replaceAll(content, ARTIFACT_ID_PATTERN, matcher -> {
            if (matcher.group(1) != null) {
                return artifactIdNew.replace('-', '_');
            }
            if (matcher.group(2) != null) {
                return camelCase;
            }
            if (matcher.group(3) != null) {
                return StrUtil.upperFirst(camelCase);
            }
            return artifactIdNew;
        });
    }

    private static String keepPomContent(String content, Pattern pattern, List<String> keeps) {
        Matcher matcher = pattern.matcher(content);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, String.format(POM_KEEP_PLACEHOLDER, keeps.size()));
            keeps.add(matcher.group());
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String keepPomCoordinates(String content, List<String> keeps) {
        // 1. 注释替换为等长空白：位置不变，且注释中的标签不参与识别
        char[] chars = content.toCharArray();
        Matcher commentMatcher = POM_COMMENT.matcher(content);
        while (commentMatcher.find()) {
            Arrays.fill(chars, commentMatcher.start(), commentMatcher.end(), ' ');
        }
        String xml = new String(chars);
        // 2. 按标签层级，收集每个元素的直接子元素 groupId、artifactId 的位置：{ 开始, 值开始, 值结束, 结束 }
        Map<Integer, Map<String, int[]>> coordinates = new HashMap<>(); // key：父元素开始标签的位置
        Deque<Integer> parents = new ArrayDeque<>();
        Matcher tagMatcher = POM_TAG.matcher(xml);
        while (tagMatcher.find()) {
            boolean endTag = !tagMatcher.group(1).isEmpty();
            String name = tagMatcher.group(2);
            if (!tagMatcher.group(3).isEmpty()) { // 自闭合元素：没有值，也不影响层级
                continue;
            }
            if ("groupId".equals(name) || "artifactId".equals(name)) { // 叶子元素：记录到父元素下，无需入栈
                if (parents.isEmpty()) {
                    continue;
                }
                Map<String, int[]> coordinate = coordinates.computeIfAbsent(parents.peek(), key -> new HashMap<>());
                if (!endTag) {
                    coordinate.put(name, new int[]{tagMatcher.start(), tagMatcher.end(), -1, -1});
                } else if (coordinate.containsKey(name)) {
                    coordinate.get(name)[2] = tagMatcher.start();
                    coordinate.get(name)[3] = tagMatcher.end();
                }
            } else if (!endTag) {
                parents.push(tagMatcher.start());
            } else if (!parents.isEmpty()) {
                parents.pop();
            }
        }
        // 3. 将外部制品坐标的 groupId、artifactId 元素替换为占位符
        List<int[]> ranges = new ArrayList<>();
        for (Map<String, int[]> coordinate : coordinates.values()) {
            int[] groupId = coordinate.get("groupId");
            int[] artifactId = coordinate.get("artifactId");
            if (groupId != null && groupId[3] > 0 && artifactId != null && artifactId[3] > 0
                    && POM_KEEP_ARTIFACT_IDS.getOrDefault(xml.substring(groupId[1], groupId[2]).trim(), Collections.emptySet())
                        .contains(xml.substring(artifactId[1], artifactId[2]).trim())) {
                ranges.add(groupId);
                ranges.add(artifactId);
            }
        }
        ranges.sort(Comparator.comparingInt(range -> range[0]));
        StringBuilder result = new StringBuilder();
        int last = 0;
        for (int[] range : ranges) {
            result.append(content, last, range[0]).append(String.format(POM_KEEP_PLACEHOLDER, keeps.size()));
            keeps.add(content.substring(range[0], range[3]));
            last = range[3];
        }
        return result.append(content.substring(last)).toString();
    }

    private static void writeFile(File file, String fileContent, String projectBaseDir,
                                  String projectBaseDirNew, String packageNameNew, String artifactIdNew) {
        String newPath = buildNewFilePath(file, projectBaseDir, projectBaseDirNew, packageNameNew, artifactIdNew);
        FileUtil.writeUtf8String(fileContent, newPath);
    }

    private static void copyFile(File file, String projectBaseDir,
                                 String projectBaseDirNew, String packageNameNew, String artifactIdNew) {
        String newPath = buildNewFilePath(file, projectBaseDir, projectBaseDirNew, packageNameNew, artifactIdNew);
        FileUtil.copyFile(file, new File(newPath));
    }

    private static String buildNewFilePath(File file, String projectBaseDir,
                                           String projectBaseDirNew, String packageNameNew, String artifactIdNew) {
        String newPath = file.getPath().replace(projectBaseDir, projectBaseDirNew) // 新目录
                .replace(PACKAGE_NAME.replaceAll("\\.", Matcher.quoteReplacement(separator)),
                        packageNameNew.replaceAll("\\.", Matcher.quoteReplacement(separator)));
        return replaceArtifactId(newPath, artifactIdNew); // 与文件内容的替换规则一致，保证文件名与类名一致
    }

    private static String getFileType(File file) {
        return file.length() > 0 ? FileTypeUtil.getType(file) : "";
    }

}
