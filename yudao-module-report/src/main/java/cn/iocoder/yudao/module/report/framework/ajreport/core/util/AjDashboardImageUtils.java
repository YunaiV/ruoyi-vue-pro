package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import lombok.extern.slf4j.Slf4j;

// TODO @AI：挪到 core/util 包？DONE：已从 core/dashboard 挪到 core/util，Excel 导出（AjExcelServiceImpl）也读图片，不只属于大屏
/**
 * 大屏导出时读取图片内容的工具类
 *
 * 只读取「属于宿主文件服务」的地址：地址（去掉查询串后）必须与文件服务已记录的某个文件的访问地址完全一致，内容直接经文件服务
 * 读取，不发起任何出站 HTTP 请求，因此大屏配置里写成任意内网/外网地址都不会被当成下载目标。
 * 不用 HttpUtil 按地址下载：那样导出能读的范围会从文件服务登记过的文件扩大到服务端能访问的任意地址
 *
 * @author 芋道源码
 */
@Slf4j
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
     * @return 文件内容；地址不属于宿主文件服务、文件不存在、超过大小上限或读取失败时返回 null，调用方保留原地址
     */
    public static byte[] read(String url, long maxBytes) {
        // 1. 按访问地址查文件服务的记录，同一地址有多条时取最新的
        String normalized = normalize(url);
        if (normalized == null) {
            return null;
        }
        FileDO file = CollUtil.getLast(SpringUtil.getBean(FileMapper.class).selectList(FileDO::getUrl, normalized));
        if (file == null || (file.getSize() != null && file.getSize() > maxBytes)) {
            return null;
        }

        // 2. 经文件服务读取内容
        try {
            byte[] content = SpringUtil.getBean(FileService.class).getFileContent(file.getConfigId(), file.getPath());
            return content == null || content.length > maxBytes ? null : content;
        } catch (Exception ex) {
            log.warn("[read][读取文件服务的图片失败，保留原地址] url={}", normalized, ex);
            return null;
        }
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
