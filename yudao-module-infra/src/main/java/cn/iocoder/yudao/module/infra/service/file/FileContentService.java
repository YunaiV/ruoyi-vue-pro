package cn.iocoder.yudao.module.infra.service.file;

import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileContentDO;

/**
 * 文件内容 Service 接口
 *
 * @author 芋道源码
 */
public interface FileContentService {

    /**
     * 创建文件内容
     *
     * 同一配置、路径允许存在多条，读取时以最后创建的为准
     *
     * @param configId 配置编号
     * @param path 文件路径
     * @param content 文件内容
     * @return 编号
     */
    Long createFileContent(Long configId, String path, byte[] content);

    /**
     * 删除指定配置、路径下的全部文件内容
     *
     * @param configId 配置编号
     * @param path 文件路径
     */
    void deleteFileContentListByConfigIdAndPath(Long configId, String path);

    /**
     * 查询指定配置、路径下最新的文件内容
     *
     * @param configId 配置编号
     * @param path 文件路径
     * @return 文件内容；不存在时返回 null
     */
    FileContentDO getLatestFileContentByConfigIdAndPath(Long configId, String path);

}
