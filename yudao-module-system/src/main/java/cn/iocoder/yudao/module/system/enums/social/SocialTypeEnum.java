package cn.iocoder.yudao.module.system.enums.social;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 社交平台的类型枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SocialTypeEnum implements ArrayValuable<Integer> {

    /**
     * Gitee
     *
     * @see <a href="https://gitee.com/api/v5/oauth_doc#/">接入文档</a>
     */
    GITEE(10, "GITEE", true),
    /**
     * 钉钉
     *
     * 使用新版登录，对应 JustAuth 的 DINGTALK_V2，相关反馈：https://t.zsxq.com/QY7xI
     *
     * @see <a href="https://open.dingtalk.com/document/app/obtain-identity-credentials">接入文档</a>
     */
    DINGTALK(20, "DINGTALK_V2", true),

    /**
     * 企业微信
     *
     * @see <a href="https://xkcoding.com/2019/08/06/use-justauth-integration-wechat-enterprise.html">接入文档</a>
     */
    WECHAT_ENTERPRISE(30, "WECHAT_ENTERPRISE", true),
    /**
     * 微信公众平台 - 移动端 H5
     *
     * @see <a href="https://www.cnblogs.com/juewuzhe/p/11905461.html">接入文档</a>
     */
    WECHAT_MP(31, "WECHAT_MP", false),
    /**
     * 微信开放平台 - 网站应用 PC 端扫码授权登录
     *
     * @see <a href="https://justauth.wiki/guide/oauth/wechat_open/#_2-申请开发者资质认证">接入文档</a>
     */
    WECHAT_OPEN(32, "WECHAT_OPEN", true),
    /**
     * 微信小程序
     *
     * @see <a href="https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/login.html">接入文档</a>
     */
    WECHAT_MINI_PROGRAM(34, "WECHAT_MINI_PROGRAM", false),
    /**
     * 支付宝小程序
     *
     * @see <a href="https://opendocs.alipay.com/mini/05dxgc?pathHash=1a3ecb13">接入文档</a>
     */
    ALIPAY_MINI_PROGRAM(40, "ALIPAY", false),

    /**
     * QQ 互联 - 网站应用授权登录
     *
     * @see <a href="https://wiki.connect.qq.com/准备工作_oauth2-0">接入文档</a>
     */
    QQ(50, "QQ", true),
    /**
     * 微博 - 网站应用授权登录
     *
     * @see <a href="https://open.weibo.com/wiki/授权机制说明">接入文档</a>
     */
    WEIBO(60, "WEIBO", true),
    ;

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SocialTypeEnum::getType).toArray(Integer[]::new);

    /**
     * 类型
     */
    private final Integer type;
    /**
     * 类型的标识
     */
    private final String source;
    /**
     * 是否需要编码回调地址
     *
     * true：JustAuth 直接拼接 redirect_uri，需要由我们先编码，否则回调地址中的 #、& 会截断后面的 state 等参数。相关反馈：https://t.zsxq.com/gsbZN
     * false：JustAuth 已经编码（微信公众号），或者不使用回调地址（小程序）
     */
    private final boolean encodeRedirectUri;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static SocialTypeEnum valueOfType(Integer type) {
        return ArrayUtil.firstMatch(o -> o.getType().equals(type), values());
    }

}
