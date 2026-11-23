package cn.iocoder.yudao.module.report.service.ajreport.dashboard;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

// TODO @AI：这个有必要独立类么？另外，要不要抽成 utils 啥的？或者 hutool 里面覆盖了？或者啥的。。。有点怪；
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

    @Resource
    private FileMapper fileMapper;
    @Resource
    private FileService fileService;

    /**
     * 读取宿主文件服务里的文件
     *
     * @param url      大屏配置里引用的图片地址
     * @param maxBytes 文件大小上限
     * @return 文件；地址不属于宿主文件服务、文件不存在、超过大小上限或读取失败时返回 null
     */
    public Image read(String url, long maxBytes) {
        String normalized = normalize(url);
        if (normalized == null) {
            return null;
        }
        List<FileDO> files = fileMapper.selectList(FileDO::getUrl, normalized);
        if (files.isEmpty()) {
            return null;
        }
        FileDO file = files.get(files.size() - 1);
        if (file.getSize() != null && file.getSize() > maxBytes) {
            return null;
        }
        try {
            byte[] content = fileService.getFileContent(file.getConfigId(), file.getPath());
            if (content == null || content.length > maxBytes) {
                return null;
            }
            return new Image(content, StrUtil.blankToDefault(file.getName(), file.getPath()));
        } catch (Exception ex) {
            log.warn("[read][读取文件服务的图片失败，保留原地址] url={}", normalized, ex);
            return null;
        }
    }

    private static String normalize(String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        String result = url.trim();
        int end = result.length();
        for (char c : new char[]{'?', '#'}) {
            int index = result.indexOf(c);
            if (index >= 0 && index < end) {
                end = index;
            }
        }
        result = result.substring(0, end);
        return result.isEmpty() || result.length() > MAX_URL_LENGTH ? null : result;
    }

    /**
     * 读取到的图片；不用 record，保持 JDK 8 可编译，访问方法名同 record
     */
    public static final class Image {

        /**
         * 内容
         */
        private final byte[] content;
        /**
         * 文件名，用于推断扩展名
         */
        private final String name;

        public Image(byte[] content, String name) {
            this.content = content;
            this.name = name;
        }

        public byte[] content() {
            return content;
        }

        public String name() {
            return name;
        }

    }

}
