package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// TODO @AI：这个有必要独立类么？另外，要不要抽成 utils 啥的？或者 hutool 里面覆盖了？或者啥的。。。有点怪；CANCEL：保留独立的 Bean。它是大屏导出读取图片的唯一入口，承担安全边界：只认文件服务记录过的地址，内容经文件服务读取，不发起出站请求（hutool 的 HttpUtil 下载会把任意内网地址当成下载目标）；infra 的 FileApi 没有按地址读取文件的方法，只能经 FileMapper、FileService，集中在这里也便于大屏 Service 的单测替换。R8 去掉了只为文件名存在的 Image 包装（文件名没有用到），直接返回内容
// TODO @芋艿：需要在 review 下！
/**
 * 大屏导出时读取图片内容
 *
 * 只读取「属于宿主文件服务」的地址：地址（去掉查询串后）必须与文件服务已记录的某个文件的访问地址完全一致，内容直接经文件服务
 * 读取，不发起任何出站 HTTP 请求，因此大屏配置里写成任意内网/外网地址都不会被当成下载目标
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjDashboardImageReader {

    private static final int MAX_URL_LENGTH = 1024;

    // TODO @AI：暂时不要依赖这个。。。只通过 HttpUtil 去下载图片；url 存储全路径；CANCEL：待用户确认。改成 HttpUtil 按地址下载，
    // 导出时服务端会请求大屏配置里写的任意地址（含内网地址），即类注释里说的出站下载；本轮要求不移除现有安全边界，先保留经文件服务读取
    // TODO @AI：没事，按照我说的风格搞下；
    @Resource
    private FileMapper fileMapper;
    @Resource
    private FileService fileService;

    /**
     * 读取宿主文件服务里的文件
     *
     * @param url      大屏配置里引用的图片地址
     * @param maxBytes 文件大小上限
     * @return 文件内容；地址不属于宿主文件服务、文件不存在、超过大小上限或读取失败时返回 null
     */
    public byte[] read(String url, long maxBytes) {
        // 1. 按访问地址查文件服务的记录，同一地址有多条时取最新的
        String normalized = normalize(url);
        if (normalized == null) {
            return null;
        }
        FileDO file = CollUtil.getLast(fileMapper.selectList(FileDO::getUrl, normalized));
        if (file == null || (file.getSize() != null && file.getSize() > maxBytes)) {
            return null;
        }

        // 2. 经文件服务读取内容
        try {
            byte[] content = fileService.getFileContent(file.getConfigId(), file.getPath());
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
        String result = StrUtil.subBefore(StrUtil.subBefore(url.trim(), '?', false), '#', false);
        return result.isEmpty() || result.length() > MAX_URL_LENGTH ? null : result;
    }

}
