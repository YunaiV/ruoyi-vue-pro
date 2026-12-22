package cn.iocoder.yudao.module.infra.service.file;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FileCreateReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePresignedUrlRespVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import jakarta.validation.constraints.NotEmpty;

import java.io.InputStream;
import java.util.List;

/**
 * 文件 Service 接口
 *
 * @author 芋道源码
 */
public interface FileService {

    /**
     * 查询文件分页
     *
     * @param pageReqVO 分页查询
     * @return 文件分页
     */
    PageResult<FileDO> getFilePage(FilePageReqVO pageReqVO);

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content   文件内容
     * @param name      文件名称，允许空
     * @param directory 目录，允许空
     * @param type      文件的 MIME 类型，允许空
     * @return 文件路径
     */
    String createFile(@NotEmpty(message = "文件内容不能为空") byte[] content,
                      String name, String directory, String type);

    /**
     * 保存文件流，边读边写到文件存储器，并返回文件的访问路径
     *
     * @param content   文件流，由调用方关闭
     * @param size      文件大小，单位：字节
     * @param name      文件名称，允许空
     * @param directory 目录，允许空
     * @param type      文件的 MIME 类型，允许空；以实际文件内容探测的类型为准
     * @return 文件路径
     */
    String createFile(InputStream content, long size, String name, String directory, String type);

    /**
     * 生成文件预签名地址信息，用于上传
     *
     * @param name      文件名
     * @param directory 目录
     * @return 预签名地址信息
     */
    FilePresignedUrlRespVO presignPutUrl(@NotEmpty(message = "文件名不能为空") String name,
                                         String directory);

    /**
     * 生成文件预签名地址信息，用于读取
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    String presignGetUrl(String url, Integer expirationSeconds);

    /**
     * 批量生成文件预签名地址，用于读取
     *
     * @param urls 完整的文件访问地址列表
     * @param expirationSeconds 访问有效期，单位秒
     * @return 按输入顺序返回的文件预签名地址列表
     */
    List<String> presignGetUrlList(List<String> urls, Integer expirationSeconds);

    /**
     * 新增文件
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createFile(FileCreateReqVO createReqVO);

    /**
     * 查询文件
     *
     * @param id 编号
     * @return 文件
     */
    FileDO getFile(Long id);

    /**
     * 删除文件
     *
     * @param id 编号
     */
    void deleteFile(Long id) throws Exception;

    /**
     * 批量删除文件
     *
     * @param ids 编号列表
     */
    void deleteFileList(List<Long> ids) throws Exception;

    /**
     * 查询文件内容
     *
     * @param configId 配置编号
     * @param path     文件路径
     * @return 文件内容
     */
    byte[] getFileContent(Long configId, String path) throws Exception;

    /**
     * 按访问地址读取已登记文件的内容
     *
     * 同一地址有多条记录时取查询结果的最后一条；只经文件存储器读取，不按地址下载
     *
     * @param url      完整的文件访问地址
     * @param maxBytes 文件大小上限，单位：字节；记录的大小、读取到的内容超过上限时都不返回
     * @return 文件内容；地址没有登记、超过大小上限、内容为空或读取存储失败时返回 null，查询文件记录失败时抛出异常
     */
    byte[] getFileContentByUrl(String url, long maxBytes);

    /**
     * 打开文件流，用于边读边写
     *
     * @param configId 配置编号
     * @param path     文件路径
     * @return 文件流，由调用方关闭；文件不存在时，部分客户端返回 null
     */
    InputStream getFileStream(Long configId, String path) throws Exception;

    /**
     * 查询文件
     *
     * @param configId 配置编号
     * @param path     文件路径
     * @return 文件
     */
    FileDO getFileByConfigIdAndPath(Long configId, String path);

}
