package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;

/**
 * 大屏导出时读取图片内容的工具类
 *
 * 只读取宿主文件服务已登记的文件：地址去掉查询串和锚点后，须与文件记录的访问地址完全一致，内容经文件服务读取。
 * 不按地址发起出站 HTTP 请求，避免导出能读的范围扩大到服务端能访问的任意地址
 *
 * @author 芋道源码
 */
public final class AjDashboardImageUtils {

    /**
     * 图片地址的最大长度
     */
    private static final int MAX_URL_LENGTH = 1024;

    /**
     * 读取宿主文件服务里的图片
     *
     * @param url      大屏配置里引用的图片地址
     * @param maxBytes 文件大小上限
     * @return 文件内容；地址不属于宿主文件服务、文件不存在、超过大小上限或读取存储失败时返回 null，调用方保留原地址。
     *         查询文件记录失败时异常继续抛出
     */
    public static byte[] read(String url, long maxBytes) {
        String normalized = normalize(url);
        if (normalized == null) {
            return null;
        }
        return SpringUtil.getBean(FileApi.class).getFileContentByUrl(normalized, maxBytes);
    }

    /**
     * 去掉首尾空白和查询串、锚点；空白或过长的地址返回 null
     */
    private static String normalize(String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        String result = HttpUtils.removeUrlPathQueryAndFragment(url.trim());
        return result.isEmpty() || result.length() > MAX_URL_LENGTH ? null : result;
    }

}
