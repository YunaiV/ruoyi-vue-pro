package cn.iocoder.yudao.module.infra.service.file;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.config.FileConfigPageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.config.FileConfigSaveReqVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileConfigDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileConfigMapper;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClientFactory;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.enums.FileStorageEnum;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.Getter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.cache.CacheUtils.buildAsyncReloadingCache;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_DELETE_FAIL_MASTER;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_NOT_EXISTS;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_REBUILD_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_STORAGE_INVALID;

/**
 * 文件配置 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class FileConfigServiceImpl implements FileConfigService {

    /**
     * 主配置在 {@link #clientCache} 中的缓存编号
     */
    private static final Long CACHE_MASTER_ID = 0L;
    private static final int FILE_URL_BATCH_SIZE = 500;

    /**
     * {@link FileClient} 缓存，通过它异步刷新 fileClientFactory
     */
    @Getter
    private final LoadingCache<Long, FileClient> clientCache = buildAsyncReloadingCache(Duration.ofSeconds(10L),
            new CacheLoader<Long, FileClient>() {

                @Override
                public FileClient load(Long id) {
                    FileConfigDO config = ObjUtil.equals(CACHE_MASTER_ID, id) ?
                            fileConfigMapper.selectByMaster() : fileConfigMapper.selectById(id);
                    if (config != null) {
                        fileClientFactory.createOrUpdateFileClient(config.getId(), config.getStorage(), config.getConfig());
                    }
                    return fileClientFactory.getFileClient(null == config ? id : config.getId());
                }

            });

    @Resource
    private FileConfigMapper fileConfigMapper;
    @Resource
    private FileMapper fileMapper;

    @Resource
    private FileClientFactory fileClientFactory;
    @Resource
    private Validator validator;

    @Override
    public Long createFileConfig(FileConfigSaveReqVO createReqVO) {
        // 1. 构建文件配置：config 不能按同名字段复制，需要按存储器解析成对应的配置类并校验
        FileConfigDO fileConfig = new FileConfigDO().setId(createReqVO.getId())
                .setName(createReqVO.getName()).setStorage(createReqVO.getStorage()).setRemark(createReqVO.getRemark())
                .setConfig(parseClientConfig(createReqVO.getStorage(), createReqVO.getConfig()))
                .setMaster(false); // 默认非 master

        // 2. 保存文件配置
        fileConfigMapper.insert(fileConfig);
        return fileConfig.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFileConfig(FileConfigSaveReqVO updateReqVO) {
        // 校验存在
        FileConfigDO config = getFileConfigForUpdate(updateReqVO.getId());
        // 更新：存储器不允许修改，沿用原值，保证 config 与 storage 的类型一致（运行期客户端只会刷新原实例）
        FileConfigDO updateObj = new FileConfigDO().setId(updateReqVO.getId())
                .setName(updateReqVO.getName()).setRemark(updateReqVO.getRemark())
                .setStorage(config.getStorage())
                .setConfig(parseClientConfig(config.getStorage(), updateReqVO.getConfig()));
        fileConfigMapper.updateById(updateObj);

        // 同一配置迁移存储桶或域名后，按原始对象名更新地址。仅修改密钥、备注时无需扫描文件表。
        if (updateObj.getConfig() instanceof S3FileClientConfig current
                && config.getConfig() instanceof S3FileClientConfig previous
                && !current.resolveDomain().equals(previous.resolveDomain())) {
            rebuildFileUrls(config.getId(), current);
        }

        // 清空缓存
        clearCache(config.getId(), config.getMaster());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long rebuildFileUrls(Long id) {
        FileConfigDO config = getFileConfigForUpdate(id);
        if (!(config.getConfig() instanceof S3FileClientConfig s3)) {
            throw exception(FILE_CONFIG_REBUILD_NOT_SUPPORTED);
        }
        return rebuildFileUrls(id, s3);
    }

    // 同一配置的保存和手动重建串行执行，避免并发重建时使用旧配置覆盖新地址
    private FileConfigDO getFileConfigForUpdate(Long id) {
        FileConfigDO config = fileConfigMapper.selectOneForUpdate(FileConfigDO::getId, id);
        if (config == null) {
            throw exception(FILE_CONFIG_NOT_EXISTS);
        }
        return config;
    }

    private long rebuildFileUrls(Long configId, S3FileClientConfig config) {
        long count = 0;
        Long afterId = null;
        while (true) {
            List<FileDO> files = fileMapper.selectUrlBatch(configId, afterId, FILE_URL_BATCH_SIZE);
            if (files.isEmpty()) {
                return count;
            }
            List<FileDO> updates = new ArrayList<>();
            for (FileDO file : files) {
                if (StrUtil.isEmpty(file.getPath())) {
                    continue;
                }
                String url = config.buildFileUrl(file.getPath());
                if (!url.equals(file.getUrl())) {
                    updates.add(new FileDO().setId(file.getId()).setUrl(url));
                }
            }
            if (!updates.isEmpty()) {
                fileMapper.updateBatch(updates);
                count += updates.size();
            }
            if (files.size() < FILE_URL_BATCH_SIZE) {
                return count;
            }
            afterId = files.get(files.size() - 1).getId();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFileConfigMaster(Long id) {
        // 校验存在
        validateFileConfigExists(id);
        // 更新其它为非 master
        fileConfigMapper.updateBatch(new FileConfigDO().setMaster(false));
        // 更新
        fileConfigMapper.updateById(new FileConfigDO().setId(id).setMaster(true));

        // 清空缓存
        clearCache(null, true);
    }

    /**
     * 按存储器解析并校验客户端配置
     *
     * 历史数据可能残留不合法的存储器，此时抛出 FILE_CONFIG_STORAGE_INVALID。
     * 配置不满足存储器对应配置类的校验规则时，抛出参数校验异常。
     *
     * @param storage 存储器
     * @param config  前端提交的配置
     * @return 存储器对应的客户端配置
     */
    private FileClientConfig parseClientConfig(Integer storage, Map<String, Object> config) {
        // 获取配置类（历史数据可能残留不合法的存储器，明确报错，避免 NPE）
        FileStorageEnum storageEnum = FileStorageEnum.getByStorage(storage);
        if (storageEnum == null) {
            throw exception(FILE_CONFIG_STORAGE_INVALID, storage);
        }
        FileClientConfig clientConfig = JsonUtils.parseObject2(JsonUtils.toJsonString(config), storageEnum.getConfigClass());
        // 参数校验
        ValidationUtils.validate(validator, clientConfig);
        return clientConfig;
    }

    @Override
    public void deleteFileConfig(Long id) {
        // 校验存在
        FileConfigDO config = validateFileConfigExists(id);
        if (Boolean.TRUE.equals(config.getMaster())) {
            throw exception(FILE_CONFIG_DELETE_FAIL_MASTER);
        }
        // 删除
        fileConfigMapper.deleteById(id);

        // 清空缓存
        clearCache(id, config.getMaster());
    }

    @Override
    public void deleteFileConfigList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 校验是否有主配置
        List<FileConfigDO> configs = fileConfigMapper.selectByIds(ids);
        for (FileConfigDO config : configs) {
            if (Boolean.TRUE.equals(config.getMaster())) {
                throw exception(FILE_CONFIG_DELETE_FAIL_MASTER);
            }
        }

        // 批量删除
        fileConfigMapper.deleteByIds(ids);

        // 清空缓存
        ids.forEach(id -> clearCache(id, false));
    }

    /**
     * 清空指定文件配置的客户端缓存
     *
     * @param id     配置编号
     * @param master 是否主配置
     */
    private void clearCache(Long id, Boolean master) {
        if (id != null) {
            clientCache.invalidate(id);
        }
        if (Boolean.TRUE.equals(master)) {
            clientCache.invalidate(CACHE_MASTER_ID);
        }
    }

    /**
     * 校验文件配置是否存在
     *
     * @param id 配置编号
     * @return 文件配置
     */
    @VisibleForTesting
    FileConfigDO validateFileConfigExists(Long id) {
        FileConfigDO config = fileConfigMapper.selectById(id);
        if (config == null) {
            throw exception(FILE_CONFIG_NOT_EXISTS);
        }
        return config;
    }

    @Override
    public FileConfigDO getFileConfig(Long id) {
        return fileConfigMapper.selectById(id);
    }

    @Override
    public PageResult<FileConfigDO> getFileConfigPage(FileConfigPageReqVO pageReqVO) {
        return fileConfigMapper.selectPage(pageReqVO);
    }

    @Override
    public String testFileConfig(Long id) throws Exception {
        // 校验存在
        validateFileConfigExists(id);
        // 上传文件
        byte[] content = ResourceUtil.readBytes("file/erweima.jpg");
        return getFileClient(id).upload(content, "public" + StrUtil.SLASH + IdUtil.fastSimpleUUID() + ".jpg", "image/jpeg");
    }

    @Override
    public FileClient getFileClient(Long id) {
        return clientCache.getUnchecked(id);
    }

    @Override
    public FileClient getMasterFileClient() {
        return clientCache.getUnchecked(CACHE_MASTER_ID);
    }

}
