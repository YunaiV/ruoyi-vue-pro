package cn.iocoder.yudao.module.system.enums.oauth2;

/**
 * OAuth2.0 客户端的通用枚举
 *
 * @author 芋道源码
 */
public interface OAuth2ClientConstants {

    /**
     * 默认的客户端编号
     */
    String CLIENT_ID_DEFAULT = "default";

    /**
     * 客户端模式的令牌的用户编号。该令牌只代表客户端，不代表任何用户，而数据库字段不允许为空，所以固定为 0
     */
    Long CLIENT_TOKEN_USER_ID = 0L;
    /**
     * 客户端模式的令牌的用户类型。不属于 UserTypeEnum 的任何类型，避免被当作管理员或会员
     */
    Integer CLIENT_TOKEN_USER_TYPE = 0;

}
