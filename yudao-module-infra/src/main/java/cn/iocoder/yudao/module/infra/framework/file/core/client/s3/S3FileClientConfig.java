package cn.iocoder.yudao.module.infra.framework.file.core.client.s3;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClientConfig;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * S3 文件客户端的配置类
 *
 * @author 芋道源码
 */
@Data
public class S3FileClientConfig implements FileClientConfig {

    /**
     * 七牛云的 endpoint 域名
     */
    public static final String ENDPOINT_QINIU = "qiniucs.com";
    /**
     * 阿里云的 endpoint 域名
     */
    public static final String ENDPOINT_ALIYUN = "aliyuncs.com";
    /**
     * 腾讯云的 endpoint 域名
     */
    public static final String ENDPOINT_TENCENT = "myqcloud.com";
    public static final String ENDPOINT_VOLCES = "volces.com"; // 火山云（字节）

    /**
     * 节点地址
     * 1. MinIO：https://www.iocoder.cn/Spring-Boot/MinIO 。例如说，http://127.0.0.1:9000
     * 2. 阿里云：https://help.aliyun.com/document_detail/31837.html
     * 3. 腾讯云：https://cloud.tencent.com/document/product/436/6224
     * 4. 七牛云：https://developer.qiniu.com/kodo/4088/s3-access-domainname
     * 5. 华为云：https://console.huaweicloud.com/apiexplorer/#/endpoint/OBS
     * 6. 火山云：https://www.volcengine.com/docs/6349/107356
     * 7. RustFS：https://docs.rustfs.com/en/administration/protocols/s3/ 。例如说，http://127.0.0.1:9000（S3 API 端口，不是 9001 控制台端口）
     */
    @NotNull(message = "endpoint 不能为空")
    private String endpoint;
    /**
     * 自定义域名
     * 1. MinIO：通过 Nginx 配置
     * 2. 阿里云：https://help.aliyun.com/document_detail/31836.html
     * 3. 腾讯云：https://cloud.tencent.com/document/product/436/11142
     * 4. 七牛云：https://developer.qiniu.com/kodo/8556/set-the-custom-source-domain-name
     * 5. 华为云：https://support.huaweicloud.com/usermanual-obs/obs_03_0032.html
     * 6. 火山云：https://www.volcengine.com/docs/6349/128983
     * 7. RustFS：不填写时为 endpoint/bucket；PathStyle 访问时需带上 /bucket，例如说 http://127.0.0.1:9000/ruoyi-vue-pro，且需前端可访问
     */
    @URL(message = "domain 必须是 URL 格式")
    private String domain;
    /**
     * 存储 Bucket
     */
    @NotNull(message = "bucket 不能为空")
    private String bucket;

    /**
     * 访问 Key
     * 1. MinIO：https://www.iocoder.cn/Spring-Boot/MinIO
     * 2. 阿里云：https://ram.console.aliyun.com/manage/ak
     * 3. 腾讯云：https://console.cloud.tencent.com/cam/capi
     * 4. 七牛云：https://portal.qiniu.com/user/key
     * 5. 华为云：https://support.huaweicloud.com/qs-obs/obs_qs_0005.html
     * 6. 火山云：https://console.volcengine.com/iam/keymanage/
     * 7. RustFS：https://docs.rustfs.com/en/installation/container/docker/ 。例如说，启动时配置的 RUSTFS_ACCESS_KEY
     */
    @NotNull(message = "accessKey 不能为空")
    private String accessKey;
    /**
     * 访问 Secret
     */
    @NotNull(message = "accessSecret 不能为空")
    private String accessSecret;

    /**
     * 是否启用 PathStyle 访问
     *
     * MinIO、RustFS：建议 true。其中，RustFS 默认使用 PathStyle，虚拟主机风格需服务端额外配置 RUSTFS_SERVER_DOMAINS
     */
    @NotNull(message = "enablePathStyleAccess 不能为空")
    private Boolean enablePathStyleAccess;

    /**
     * 是否公开访问
     *
     * true：公开访问，所有人都可以访问
     * false：私有访问，只有配置的 accessKey 才可以访问
     */
    @NotNull(message = "是否公开访问不能为空")
    private Boolean enablePublicAccess;

    /**
     * 区域
     * 1. AWS S3：https://docs.aws.amazon.com/general/latest/gr/s3.html 例如说，us-east-1、us-west-2
     * 2. MinIO：可以填任意值，通常使用 us-east-1
     * 3. 阿里云：不需要填写，会自动识别
     * 4. 腾讯云：不需要填写，会自动识别
     * 5. 七牛云：不需要填写，会自动识别
     * 6. 华为云：不需要填写，会自动识别
     * 7. 火山云：不需要填写，会自动识别
     * 8. RustFS：需与服务端的 RUSTFS_REGION 一致，默认 us-east-1；不填写时，也使用 us-east-1
     */
    private String region;

    /**
     * 基于 bucket + endpoint 构建访问的 Domain 地址
     *
     * @return Domain 地址
     */
    public String resolveDomain() {
        if (StrUtil.isNotEmpty(domain)) {
            return domain;
        }
        // 如果已经是 http 或者 https，则不进行拼接.主要适配 MinIO、RustFS
        if (HttpUtil.isHttp(endpoint) || HttpUtil.isHttps(endpoint)) {
            return StrUtil.format("{}/{}", endpoint, bucket);
        }
        // 阿里云、腾讯云、华为云都适合。七牛云比较特殊，必须有自定义域名
        return StrUtil.format("https://{}.{}", bucket, endpoint);
    }

    /**
     * 使用原始对象名构造持久化地址，不包含临时签名。
     */
    public String buildFileUrl(String path) {
        return resolveDomain() + "/" + HttpUtils.encodeUrlPath(path);
    }

    @SuppressWarnings("RedundantIfStatement")
    @AssertTrue(message = "domain 不能为空")
    @JsonIgnore
    public boolean isDomainValid() {
        // 如果是七牛，必须带有 domain
        if (StrUtil.contains(endpoint, ENDPOINT_QINIU) && StrUtil.isEmpty(domain)) {
            return false;
        }
        return true;
    }

}
