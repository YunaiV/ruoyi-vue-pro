package cn.iocoder.yudao.module.infra.service.file;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FileCreateReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePresignedUrlRespVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileConfigDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileConfigMapper;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.utils.FilePathUtils;
import cn.iocoder.yudao.module.infra.framework.file.core.utils.FileTypeUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.mime.MimeTypes;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.hutool.core.date.DatePattern.PURE_DATE_PATTERN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.*;

/**
 * 文件 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class FileServiceImpl implements FileService {

    /**
     * 允许上传的文件类型，可按业务需要调整
     */
    private static final Set<String> ALLOWED_FILE_TYPES = Collections.unmodifiableSet(CollUtil.newHashSet(
            // 图片
            "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp",
            "image/vnd.microsoft.icon", "image/tiff", "image/avif", "image/heic", "image/heif", "image/svg+xml",
            // 文档
            "application/pdf", "text/plain", "text/csv", "text/markdown", "text/html", "application/xhtml+xml",
            "application/xml", "application/json", "application/epub+zip", "message/rfc822", "application/vnd.ms-outlook",
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            // 压缩包
            "application/zip", "application/x-rar-compressed", "application/x-7z-compressed", "application/gzip",
            // 音视频
            "audio/mpeg", "audio/vnd.wave", "audio/vorbis", "audio/ogg", "audio/opus", "audio/mp4", "audio/webm",
            "audio/x-aac", "audio/x-flac", "audio/amr", "audio/x-ms-wma",
            "video/mp4", "video/quicktime", "video/x-msvideo", "video/webm", "video/x-ms-wmv", "video/x-flv",
            "application/x-matroska", "video/x-matroska"
    ));

    /**
     * 允许上传的二进制文件后缀，例如说 IoT OTA 固件的 .bin
     *
     * 为什么不直接放行 application/octet-stream？它也是所有未知后缀、未知内容的识别结果，放行后等于不限制类型。
     * 所以只放行这里的后缀，并且上传内容也必须识别为 application/octet-stream（不能是可执行文件、脚本、HTML 等）
     */
    private static final Set<String> ALLOWED_BINARY_EXTENSIONS = Collections.singleton("bin");

    /**
     * 上传文件的前缀，是否包含日期（yyyyMMdd）
     *
     * 目的：按照日期，进行分目录
     */
    static boolean PATH_PREFIX_DATE_ENABLE = true;
    /**
     * 上传文件的后缀，是否启用
     *
     * 算法：当前时间戳（毫秒）+ 5 位随机数；目的是保证文件的唯一性，避免覆盖
     * 定制：可按需调整成 UUID、或者其他方式
     */
    static boolean PATH_SUFFIX_TIMESTAMP_ENABLE = false;
    /**
     * 后缀是否作为上级目录
     *
     * true：{@code yyyyMMdd/<后缀>/原文件名.ext}；保留原文件名
     * false：{@code yyyyMMdd/原文件名_<后缀>.ext}；后缀拼到文件名
     */
    static boolean PATH_SUFFIX_AS_DIRECTORY = true;

    @Resource
    private FileMapper fileMapper;
    @Resource
    private FileConfigMapper fileConfigMapper;

    @Resource
    private FileConfigService fileConfigService;

    @Override
    public PageResult<FileDO> getFilePage(FilePageReqVO pageReqVO) {
        PageResult<FileDO> page = fileMapper.selectPage(pageReqVO);
        if (CollUtil.isEmpty(page.getList())) {
            return page;
        }
        // 兼容尚未重建的历史地址。私有桶按文件所属配置重新签名，临时签名仅用于本次响应。
        Map<Long, List<FileDO>> files = convertMultiMap(page.getList(), FileDO::getConfigId);
        for (FileConfigDO config : fileConfigMapper.selectByIds(files.keySet())) {
            if (!(config.getConfig() instanceof S3FileClientConfig s3)) {
                continue;
            }
            FileClient client = Boolean.FALSE.equals(s3.getEnablePublicAccess())
                    ? fileConfigService.getFileClient(config.getId()) : null;
            for (FileDO file : files.get(config.getId())) {
                if (StrUtil.isNotEmpty(file.getPath())) {
                    file.setUrl(client == null ? s3.buildFileUrl(file.getPath())
                            : client.presignGetUrl(file.getPath(), null));
                }
            }
        }
        return page;
    }

    @Override
    @SneakyThrows
    public String createFile(byte[] content, String name, String directory, String type) {
        // 1.1 处理 name 的合法性，禁止携带目录路径
        name = FilePathUtils.validateFileName(name);

        // 1.2.1 校验文件内容和类型，不信任客户端传入的 type
        if (ArrayUtil.isEmpty(content)) {
            throw exception(FILE_IS_EMPTY);
        }
        type = FileTypeUtils.getMineType(content, name);
        validateContentType(type, name);
        // 1.2.2 处理 name 为空的情况
        if (StrUtil.isEmpty(name)) {
            name = DigestUtil.sha256Hex(content);
        }
        name = appendExtension(name, type);

        // 2.1 生成上传的 path，需要保证唯一
        String path = generateUploadPath(name, directory);
        // 2.2 上传到文件存储器
        FileClient client = fileConfigService.getMasterFileClient();
        Assert.notNull(client, "客户端(master) 不能为空");
        String url = client.upload(content, path, type);

        // 3. 保存到数据库
        fileMapper.insert(new FileDO().setConfigId(client.getId())
                .setName(name).setPath(path).setUrl(url)
                .setType(type).setSize((long) content.length));
        return url;
    }

    @Override
    @SneakyThrows
    public String createFile(InputStream content, long size, String name, String directory, String type) {
        // 1.1 处理 name 的合法性，禁止携带目录路径
        name = FilePathUtils.validateFileName(name);
        if (size <= 0) {
            throw exception(FILE_IS_EMPTY);
        }
        File tempFile = null;
        try {
            // 1.2 name 为空时按内容摘要命名：先边读边写到临时文件计算摘要，再从临时文件上传，不把整个文件读入内存
            if (StrUtil.isEmpty(name)) {
                tempFile = FileUtil.createTempFile();
                FileUtil.writeFromStream(content, tempFile, false);
                name = DigestUtil.sha256Hex(tempFile);
                size = tempFile.length();
            }
            try (InputStream tempInput = tempFile != null ? FileUtil.getInputStream(tempFile) : null) {
                // 支持 mark / reset，类型探测只读取文件头部，读取后重置，上传时不丢失头部内容
                InputStream input = new BufferedInputStream(tempInput != null ? tempInput : content);
                return doCreateFile(input, size, name, directory);
            }
        } finally {
            FileUtil.del(tempFile);
        }
    }

    /**
     * 上传文件到 master 存储器，并保存文件记录
     *
     * content 必须支持 mark / reset。探测类型时只读取头部，读取后重置，上传时不丢失内容。
     * 文件类型按实际内容识别，不信任客户端传入的类型。上传成功后才写数据库。
     *
     * @param content   文件内容
     * @param size      文件大小
     * @param name      原文件名
     * @param directory 目录，允许空
     * @return 文件访问地址
     */
    private String doCreateFile(InputStream content, long size, String name, String directory) throws Exception {
        // 1.1 校验文件内容非空和实际类型，不信任客户端传入的 type
        content.mark(1);
        if (content.read() < 0) {
            throw exception(FILE_IS_EMPTY);
        }
        content.reset();
        String type = FileTypeUtils.getMineType(content, name);
        validateContentType(type, name);
        // 1.2 如果 name 没有后缀，则按类型补充后缀
        name = appendExtension(name, type);

        // 2.1 生成上传的 path，需要保证唯一
        String path = generateUploadPath(name, directory);
        // 2.2 边读边写到文件存储器
        FileClient client = fileConfigService.getMasterFileClient();
        Assert.notNull(client, "客户端(master) 不能为空");
        String url = client.upload(content, size, path, type);

        // 3. 保存到数据库
        fileMapper.insert(new FileDO().setConfigId(client.getId())
                .setName(name).setPath(path).setUrl(url)
                .setType(type).setSize(size));
        return url;
    }

    /**
     * 校验文件的实际类型：必须在允许上传的类型内，且图片、二进制文件的后缀与实际类型一致
     *
     * @param type 文件内容探测的类型
     * @param name 文件名
     */
    @VisibleForTesting
    void validateContentType(String type, String name) {
        String nameType = StrUtil.isNotEmpty(FileUtil.extName(name)) ? validateFileType(name) : null;
        if (!isAllowedFileType(type, name)
                // 图片、二进制文件（例如说 .bin 固件）：内容识别的类型，必须与后缀一致
                || ((FileTypeUtils.isImage(nameType) || isAllowedBinaryFile(nameType, name))
                    && ObjUtil.notEqual(type, nameType))) {
            throw exception(FILE_TYPE_NOT_ALLOWED);
        }
    }

    /**
     * 如果 name 没有后缀，则按文件类型补充后缀
     *
     * @param name 文件名
     * @param type 文件类型
     * @return 文件名
     */
    private static String appendExtension(String name, String type) {
        if (StrUtil.isNotEmpty(FileUtil.extName(name))) {
            return name;
        }
        String extension = FileTypeUtils.getExtension(type);
        return StrUtil.isNotEmpty(extension) ? name + extension : name;
    }

    /**
     * 生成上传的文件路径：按配置拼接日期前缀、唯一后缀和目录
     *
     * @param name      文件名
     * @param directory 目录，允许空
     * @return 文件路径
     */
    @VisibleForTesting
    String generateUploadPath(String name, String directory) {
        // 1.1 处理 name 和 directory 的合法性
        name = FilePathUtils.validateFileName(name);
        FilePathUtils.validatePath(name);
        FilePathUtils.validateDirectory(directory);
        // 1.2 生成前缀、后缀
        String prefix = null;
        if (PATH_PREFIX_DATE_ENABLE) {
            prefix = LocalDateTimeUtil.format(LocalDateTimeUtil.now(), PURE_DATE_PATTERN);
        }
        String suffix = null;
        if (PATH_SUFFIX_TIMESTAMP_ENABLE) {
            // 5 位随机数，避免同一毫秒内的重复
            suffix = String.valueOf(System.currentTimeMillis()) + RandomUtil.randomInt(10000, 100000);
        }

        // 2.1 先拼接 suffix 后缀
        if (StrUtil.isNotEmpty(suffix)) {
            if (PATH_SUFFIX_AS_DIRECTORY) {
                name = suffix + StrUtil.SLASH + name;
            } else {
                String ext = FileUtil.extName(name);
                if (StrUtil.isNotEmpty(ext)) {
                    name = FileUtil.mainName(name) + StrUtil.C_UNDERLINE + suffix + StrUtil.DOT + ext;
                } else {
                    name = name + StrUtil.C_UNDERLINE + suffix;
                }
            }
        }
        // 2.2 再拼接 prefix 前缀
        if (StrUtil.isNotEmpty(prefix)) {
            name = prefix + StrUtil.SLASH + name;
        }
        // 2.3 最后拼接 directory 目录
        if (StrUtil.isNotEmpty(directory)) {
            name = directory + StrUtil.SLASH + name;
        }
        return name;
    }

    @Override
    @SneakyThrows
    public FilePresignedUrlRespVO presignPutUrl(String name, String directory) {
        // 1.1 生成上传的 path，需要保证唯一
        String path = generateUploadPath(name, directory);
        // 1.2 前端直传无法读取文件内容，此处仅校验文件名类型
        validateFileType(name);

        // 2. 获取文件预签名地址
        FileClient fileClient = fileConfigService.getMasterFileClient();
        String uploadUrl = fileClient.presignPutUrl(path);
        String visitUrl = fileClient.presignGetUrl(path, null);
        return new FilePresignedUrlRespVO().setConfigId(fileClient.getId())
                .setPath(path).setUploadUrl(uploadUrl).setUrl(visitUrl);
    }

    @Override
    public String presignGetUrl(String url, Integer expirationSeconds) {
        FileClient fileClient = fileConfigService.getMasterFileClient();
        return fileClient.presignGetUrl(url, expirationSeconds);
    }

    @Override
    public List<String> presignGetUrlList(List<String> urls, Integer expirationSeconds) {
        if (CollUtil.isEmpty(urls)) {
            return Collections.emptyList();
        }
        FileClient fileClient = fileConfigService.getMasterFileClient();
        return convertList(urls, url -> fileClient.presignGetUrl(url, expirationSeconds));
    }

    @Override
    public Long createFile(FileCreateReqVO createReqVO) {
        // 1.1 校验参数的合法性
        FilePathUtils.validatePath(createReqVO.getPath());
        createReqVO.setName(FilePathUtils.validateFileName(createReqVO.getName()));
        // 1.2 校验原文件名和存储路径的类型，前端直传不校验文件内容
        String type = validateFileType(createReqVO.getName());
        if (ObjUtil.notEqual(type, validateFileType(FileUtil.getName(createReqVO.getPath())))) {
            throw exception(FILE_TYPE_NOT_ALLOWED);
        }
        createReqVO.setType(type);
        // 1.3 处理 URL 的合法性，移除 URL 中的查询参数（例如签名参数），保证 URL 的唯一性
        createReqVO.setUrl(HttpUtils.removeUrlQuery(createReqVO.getUrl())); // 目的：移除私有桶情况下，URL 的签名参数

        // 2. 保存到数据库
        FileDO file = BeanUtils.toBean(createReqVO, FileDO.class);
        fileMapper.insert(file);
        return file.getId();
    }

    /**
     * 按文件名后缀获得类型，并校验它允许上传
     *
     * 不允许时抛出 FILE_TYPE_NOT_ALLOWED。
     *
     * @param name 文件名
     * @return 文件类型
     */
    @VisibleForTesting
    String validateFileType(String name) {
        String type = FileTypeUtils.getMineType(name);
        if (!isAllowedFileType(type, name)) {
            throw exception(FILE_TYPE_NOT_ALLOWED);
        }
        return type;
    }

    /**
     * 判断文件类型是否允许上传：在允许的类型内，或是允许的二进制文件
     *
     * @param type 文件类型
     * @param name 文件名
     * @return 是否允许
     */
    private static boolean isAllowedFileType(String type, String name) {
        return ALLOWED_FILE_TYPES.contains(type) || isAllowedBinaryFile(type, name);
    }

    /**
     * 判断是否是允许上传的二进制文件，例如说 .bin 固件
     *
     * 只有类型识别为 application/octet-stream 时，才按后缀白名单放行。后缀不区分大小写。
     *
     * @param type 文件类型
     * @param name 文件名
     * @return 是否允许
     */
    private static boolean isAllowedBinaryFile(String type, String name) {
        if (ObjUtil.notEqual(type, MimeTypes.OCTET_STREAM)) {
            return false;
        }
        String extension = FileUtil.extName(name);
        return StrUtil.isNotEmpty(extension) && ALLOWED_BINARY_EXTENSIONS.contains(extension.toLowerCase(Locale.ROOT));
    }

    @Override
    public FileDO getFile(Long id) {
        return validateFileExists(id);
    }

    @Override
    public void deleteFile(Long id) throws Exception {
        // 1.1 校验存在
        FileDO file = validateFileExists(id);
        // 1.2 校验路径合法性，避免误删文件存储器中的其他文件
        FilePathUtils.validatePath(file.getPath());

        // 2.1 从文件存储器中删除
        FileClient client = fileConfigService.getFileClient(file.getConfigId());
        Assert.notNull(client, "客户端({}) 不能为空", file.getConfigId());
        client.delete(file.getPath());

        // 2.2 删除记录
        fileMapper.deleteById(id);
    }

    @Override
    @SneakyThrows
    public void deleteFileList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 1. 先校验全部文件的路径和客户端，避免删除了部分文件存储器中的文件后才失败
        List<FileDO> files = fileMapper.selectByIds(ids);
        List<FileClient> clients = new ArrayList<>(files.size());
        for (FileDO file : files) {
            FilePathUtils.validatePath(file.getPath());
            FileClient client = fileConfigService.getFileClient(file.getConfigId());
            Assert.notNull(client, "客户端({}) 不能为空", file.getConfigId());
            clients.add(client);
        }

        // 2.1 从文件存储器中删除
        for (int i = 0; i < files.size(); i++) {
            clients.get(i).delete(files.get(i).getPath());
        }

        // 2.2 删除记录
        fileMapper.deleteByIds(ids);
    }

    /**
     * 校验文件是否存在
     *
     * @param id 文件编号
     * @return 文件
     */
    @VisibleForTesting
    FileDO validateFileExists(Long id) {
        FileDO fileDO = fileMapper.selectById(id);
        if (fileDO == null) {
            throw exception(FILE_NOT_EXISTS);
        }
        return fileDO;
    }

    @Override
    public byte[] getFileContent(Long configId, String path) throws Exception {
        // 1. 校验路径合法性
        FilePathUtils.validatePath(path);

        // 2.1 获取客户端
        FileClient client = fileConfigService.getFileClient(configId);
        Assert.notNull(client, "客户端({}) 不能为空", configId);
        // 2.2 获取文件内容
        return client.getContent(path);
    }

    @Override
    public byte[] getFileContentByUrl(String url, long maxBytes) {
        // 1. 按访问地址查文件记录，同一地址有多条时取查询结果的最后一条；记录的大小超过上限时不读取。查库异常直接抛出
        FileDO file = CollUtil.getLast(fileMapper.selectList(FileDO::getUrl, url));
        if (file == null || (file.getSize() != null && file.getSize() > maxBytes)) {
            return null;
        }

        // 2. 经文件存储器读取内容，实际内容超过上限时丢弃；读取失败时返回 null。日志只记文件编号，地址可能带签名参数
        try {
            byte[] content = getFileContent(file.getConfigId(), file.getPath());
            return content == null || content.length > maxBytes ? null : content;
        } catch (Exception ex) {
            log.warn("[getFileContentByUrl][fileId({}) 读取文件存储失败]", file.getId(), ex);
            return null;
        }
    }

    @Override
    public InputStream getFileStream(Long configId, String path) throws Exception {
        // 1. 校验路径合法性
        FilePathUtils.validatePath(path);

        // 2.1 获取客户端
        FileClient client = fileConfigService.getFileClient(configId);
        Assert.notNull(client, "客户端({}) 不能为空", configId);
        // 2.2 打开文件流，由调用方关闭
        return client.getStream(path);
    }

    @Override
    public FileDO getFileByConfigIdAndPath(Long configId, String path) {
        return fileMapper.selectLatestByConfigIdAndPath(configId, path);
    }

}
