package cn.iocoder.yudao.module.iot.gateway.service.device;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.KeyValue;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.iot.core.biz.IotDeviceCommonApi;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotDeviceRespDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductGetReqDTO;
import cn.iocoder.yudao.module.iot.core.biz.dto.IotProductRespDTO;
import cn.iocoder.yudao.module.iot.core.util.IotDeviceMessageUtils;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;

import static cn.iocoder.yudao.framework.common.util.cache.CacheUtils.buildAsyncReloadingCache;

/**
 * IoT 设备信息 Service 实现类
 *
 * @author 芋道源码
 */
@Service("iotGatewayDeviceServiceImpl") // 显式 bean 名：避免与 biz 的 IotDeviceServiceImpl 同名冲突
@Slf4j
public class IotDeviceServiceImpl implements IotDeviceService {

    private static final Duration CACHE_EXPIRE = Duration.ofMinutes(1);

    /**
     * 通过 id 查询设备的缓存
     */
    private final LoadingCache<Long, IotDeviceRespDTO> deviceCaches = buildAsyncReloadingCache(
            CACHE_EXPIRE,
            new CacheLoader<Long, IotDeviceRespDTO>() {

                @Override
                public IotDeviceRespDTO load(Long id) {
                    CommonResult<IotDeviceRespDTO> result = deviceApi.getDevice(new IotDeviceGetReqDTO().setId(id));
                    IotDeviceRespDTO device = result.getCheckedData();
                    Assert.notNull(device, "设备({}) 不能为空", id);
                    // 相互缓存
                    deviceCaches2.put(new KeyValue<>(device.getProductKey(), device.getDeviceName()), device);
                    return device;
                }

            });

    /**
     * 通过 productKey + deviceName 查询设备的缓存
     */
    private final LoadingCache<KeyValue<String, String>, IotDeviceRespDTO> deviceCaches2 = buildAsyncReloadingCache(
            CACHE_EXPIRE,
            new CacheLoader<KeyValue<String, String>, IotDeviceRespDTO>() {

                @Override
                public IotDeviceRespDTO load(KeyValue<String, String> kv) {
                    CommonResult<IotDeviceRespDTO> result = deviceApi.getDevice(new IotDeviceGetReqDTO()
                            .setProductKey(kv.getKey()).setDeviceName(kv.getValue()));
                    IotDeviceRespDTO device = result.getCheckedData();
                    Assert.notNull(device, "设备({}/{}) 不能为空", kv.getKey(), kv.getValue());
                    // 相互缓存
                    deviceCaches.put(device.getId(), device);
                    return device;
                }
            });

    /**
     * 通过 id 查询产品的缓存
     */
    private final LoadingCache<Long, IotProductRespDTO> productCaches = buildAsyncReloadingCache(
            CACHE_EXPIRE,
            new CacheLoader<Long, IotProductRespDTO>() {

                @Override
                public IotProductRespDTO load(Long id) {
                    CommonResult<IotProductRespDTO> result = deviceApi.getProduct(new IotProductGetReqDTO().setId(id));
                    IotProductRespDTO product = result.getCheckedData();
                    Assert.notNull(product, "产品({}) 不能为空", id);
                    return product;
                }

            });

    @Resource
    private IotDeviceCommonApi deviceApi;

    @Override
    public IotDeviceRespDTO getDeviceFromCache(String productKey, String deviceName) {
        return deviceCaches2.getUnchecked(new KeyValue<>(productKey, deviceName));
    }

    @Override
    public IotDeviceRespDTO getDeviceFromCache(Long id) {
        return deviceCaches.getUnchecked(id);
    }

    @Override
    public boolean isBroadcastTopicSubscribeAllowed(String topic, String productKey, String deviceName) {
        // 1. 解析 Topic 所属产品的编号：格式不正确时，不允许订阅
        Long topicProductId = IotDeviceMessageUtils.parseBroadcastTopicProductId(topic);
        if (topicProductId == null) {
            return false;
        }

        // 2. 校验产品和设备属于同一个租户：租户缺失时，不允许订阅
        try {
            IotDeviceRespDTO device = getDeviceFromCache(productKey, deviceName);
            IotProductRespDTO product = productCaches.getUnchecked(topicProductId);
            return device.getTenantId() != null
                    && ObjUtil.equal(product.getTenantId(), device.getTenantId());
        } catch (Exception e) {
            log.warn("[isBroadcastTopicSubscribeAllowed][设备({}/{}) 订阅 Topic({}) 校验失败，不允许订阅]",
                    productKey, deviceName, topic, e);
            return false;
        }
    }

}