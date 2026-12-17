package cn.iocoder.yudao.module.infra.framework.file.core.client;

import java.io.InputStream;

/**
 * 文件客户端
 *
 * @author 芋道源码
 */
public interface FileClient {

    /**
     * 获得客户端编号
     *
     * @return 客户端编号
     */
    Long getId();

    /**
     * 上传文件
     *
     * @param content 文件内容
     * @param path    相对路径
     * @param type    文件的 MIME 类型
     * @return 完整路径，即 HTTP 访问地址
     * @throws Exception 上传文件时，抛出 Exception 异常
     */
    String upload(byte[] content, String path, String type) throws Exception;

    /**
     * 上传文件流，边读边写到文件存储器
     *
     * @param content 文件流，由调用方关闭
     * @param size    文件大小，单位：字节
     * @param path    相对路径
     * @param type    文件的 MIME 类型
     * @return 完整路径，即 HTTP 访问地址
     * @throws Exception 上传文件时，抛出 Exception 异常
     */
    String upload(InputStream content, long size, String path, String type) throws Exception;

    /**
     * 删除文件
     *
     * @param path 相对路径
     * @throws Exception 删除文件时，抛出 Exception 异常
     */
    void delete(String path) throws Exception;

    /**
     * 获得文件的内容
     *
     * @param path 相对路径
     * @return 文件的内容
     */
    byte[] getContent(String path) throws Exception;

    /**
     * 打开文件流，用于边读边写
     *
     * @param path 相对路径
     * @return 文件流，由调用方关闭；文件不存在时，部分客户端返回 null
     */
    InputStream getStream(String path) throws Exception;

    // ========== 文件签名，目前仅 S3 支持 ==========

    /**
     * 生成文件预签名地址，用于上传
     *
     * @param path 相对路径
     * @return 文件预签名地址
     */
    default String presignPutUrl(String path) {
        throw new UnsupportedOperationException("不支持的操作");
    }

    /**
     * 生成文件预签名地址，用于读取
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    default String presignGetUrl(String url, Integer expirationSeconds) {
        throw new UnsupportedOperationException("不支持的操作");
    }

}
