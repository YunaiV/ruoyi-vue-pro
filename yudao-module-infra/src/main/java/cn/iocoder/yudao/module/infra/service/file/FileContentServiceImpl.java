package cn.iocoder.yudao.module.infra.service.file;

import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileContentDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileContentMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Comparator;
import java.util.List;

/**
 * 文件内容 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class FileContentServiceImpl implements FileContentService {

    @Resource
    private FileContentMapper fileContentMapper;

    @Override
    public Long createFileContent(Long configId, String path, byte[] content) {
        FileContentDO fileContent = new FileContentDO().setConfigId(configId).setPath(path).setContent(content);
        fileContentMapper.insert(fileContent);
        return fileContent.getId();
    }

    @Override
    public void deleteFileContentListByConfigIdAndPath(Long configId, String path) {
        fileContentMapper.deleteListByConfigIdAndPath(configId, path);
    }

    @Override
    public FileContentDO getLatestFileContentByConfigIdAndPath(Long configId, String path) {
        List<FileContentDO> list = fileContentMapper.selectListByConfigIdAndPath(configId, path);
        // 取 id 最大的，即最后上传的
        return list.stream().max(Comparator.comparing(FileContentDO::getId)).orElse(null);
    }

}
