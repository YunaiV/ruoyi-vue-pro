package cn.iocoder.yudao.module.lms.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import lombok.experimental.UtilityClass;

/**
 * LMS 附件工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class LmsAttachmentUtils {

    /**
     * 读取文件内容的大小上限，与单个文件的上传上限相同，单位：字节
     */
    private static final long CONTENT_MAX_BYTES = 16 * 1024 * 1024;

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
