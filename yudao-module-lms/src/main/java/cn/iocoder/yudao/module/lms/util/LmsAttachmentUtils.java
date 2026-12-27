package cn.iocoder.yudao.module.lms.util;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.net.URLDecoder;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * LMS 附件工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class LmsAttachmentUtils {

    /**
     * 短期访问地址的有效期，单位：秒
     */
    private static final int PRESIGN_EXPIRATION_SECONDS = 2 * 60 * 60;
    /**
     * 读取文件内容的大小上限，与单个文件的上传上限相同，单位：字节
     */
    private static final long CONTENT_MAX_BYTES = 16 * 1024 * 1024;

    /**
     * 构建附件列表
     *
     * @param files 提交的文件列表，允许为空
     * @return 附件列表
     */
    public static List<LmsCourseDO.Attachment> buildAttachmentList(List<LmsFileSaveReqVO> files) {
        return convertList(files, file -> {
            // 没有传文件名，或文件名没有扩展名时，从访问地址中解析
            String urlFileName = getFileName(file.getUrl());
            String name = StrUtil.blankToDefault(file.getName(), urlFileName);
            String extension = StrUtil.blankToDefault(FileUtil.extName(name), FileUtil.extName(urlFileName));
            return new LmsCourseDO.Attachment().setName(name).setFileSize(file.getFileSize())
                    .setExtension(extension).setUrl(file.getUrl());
        });
    }

    private static String getFileName(String url) {
        String path = HttpUtils.removeUrlPathQueryAndFragment(url);
        return FileUtil.getName(URLDecoder.decodeForPath(path, StandardCharsets.UTF_8)); // 文件名可能带有未编码的 %，需要容错解码
    }

    /**
     * 签发短期访问地址；存储器不支持时返回原地址
     *
     * @param fileApi 文件 API
     * @param url     文件原始访问地址，允许为空
     * @return 短期访问地址
     */
    public static String presignUrl(FileApi fileApi, String url) {
        return StrUtil.isBlank(url) ? url : fileApi.presignGetUrlQuietly(url, PRESIGN_EXPIRATION_SECONDS);
    }

    /**
     * 构建附件返回列表，访问地址为短期访问地址；只用于查看，不能用于编辑回显
     *
     * @param fileApi     文件 API
     * @param attachments 附件列表，允许为空
     * @return 附件返回列表
     */
    public static List<LmsFileRespVO> buildPresignedAttachmentList(FileApi fileApi, List<LmsCourseDO.Attachment> attachments) {
        return BeanUtils.toBean(attachments, LmsFileRespVO.class,
                file -> file.setUrl(presignUrl(fileApi, file.getUrl())));
    }

    /**
     * 读取已登记文件的内容；不访问外部地址
     *
     * @param fileApi 文件 API
     * @param url     文件原始访问地址，允许为空
     * @return 文件内容；地址为空、文件不存在、超过大小上限或读取失败时返回 null
     */
    public static byte[] getFileContent(FileApi fileApi, String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        // 1. 优先按原地址读取
        byte[] content = fileApi.getFileContentByUrl(url, CONTENT_MAX_BYTES);
        if (content != null) {
            return content;
        }
        // 2. 地址带有查询参数或锚点时，去掉后再读取一次
        String path = HttpUtils.removeUrlPathQueryAndFragment(url);
        return StrUtil.equals(path, url) ? null : fileApi.getFileContentByUrl(path, CONTENT_MAX_BYTES);
    }

}
