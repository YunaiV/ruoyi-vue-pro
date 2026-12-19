package cn.iocoder.yudao.module.infra.api.file;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 文件 API 接口
 *
 * @author 芋道源码
 */
public interface FileApi {

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @return 文件路径
     */
    default String createFile(byte[] content) {
        return createFile(content, null, null, null);
    }

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @param name 文件名称，允许空
     * @return 文件路径
     */
    default String createFile(byte[] content, String name) {
        return createFile(content, name, null, null);
    }

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @param name 文件名称，允许空
     * @param directory 目录，允许空
     * @param type 文件的 MIME 类型，允许空
     * @return 文件路径
     */
    String createFile(@NotEmpty(message = "文件内容不能为空") byte[] content,
                      String name, String directory, String type);

    /**
     * 生成文件预签名地址，用于读取
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    String presignGetUrl(@NotEmpty(message = "URL 不能为空") String url,
                         Integer expirationSeconds);

    /**
     * 批量生成文件预签名地址，用于读取
     *
     * @param urls 完整的文件访问地址列表
     * @param expirationSeconds 访问有效期，单位秒
     * @return 按输入顺序返回的文件预签名地址列表
     */
    List<String> presignGetUrlList(
            @NotNull(message = "URL 列表不能为空") List<@NotEmpty(message = "URL 不能为空") String> urls,
            Integer expirationSeconds);

    /**
     * 生成文件预签名地址，用于读取
     *
     * 不支持预签名的存储（例如本地、数据库），直接返回原地址；其它异常继续抛出
     *
     * @param url 完整的文件访问地址
     * @return 文件预签名地址
     */
    default String presignGetUrlQuietly(String url) {
        return presignGetUrlQuietly(url, null);
    }

    /**
     * 生成文件预签名地址，用于读取
     *
     * 不支持预签名的存储（例如本地、数据库），直接返回原地址；其它异常继续抛出
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    default String presignGetUrlQuietly(String url, Integer expirationSeconds) {
        try {
            return presignGetUrl(url, expirationSeconds);
        } catch (UnsupportedOperationException e) {
            return url;
        }
    }

}
