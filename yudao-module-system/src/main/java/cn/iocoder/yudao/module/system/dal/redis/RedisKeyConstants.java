package cn.iocoder.yudao.module.system.dal.redis;

import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;

/**
 * System Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 扫码登录的临时记录
     * <p>
     * KEY 格式：auth_qrcode:{qrcodeId}，有租户上下文时追加 :{tenantId}
     * VALUE 数据类型：Hash，status、userId、secretHash；固定 180 秒过期
     */
    String AUTH_QRCODE = "auth_qrcode:%s";

    /**
     * 指定部门的所有子部门编号数组的缓存
     * <p>
     * KEY 格式：dept_children_ids:{id}
     * VALUE 数据类型：String 子部门编号集合
     */
    String DEPT_CHILDREN_ID_LIST = "dept_children_ids";

    /**
     * 角色的缓存
     * <p>
     * KEY 格式：role:{id}
     * VALUE 数据类型：String 角色信息
     */
    String ROLE = "role";

    /**
     * 用户拥有的角色编号的缓存
     * <p>
     * KEY 格式：user_role_ids:{userId}
     * VALUE 数据类型：String 角色编号集合
     */
    String USER_ROLE_ID_LIST = "user_role_ids";

    /**
     * 拥有指定菜单的角色编号的缓存
     * <p>
     * KEY 格式：menu_role_ids:{menuId}
     * VALUE 数据类型：String 角色编号集合
     */
    String MENU_ROLE_ID_LIST = "menu_role_ids";

    /**
     * 拥有权限对应的菜单编号数组的缓存
     * <p>
     * KEY 格式：permission_menu_ids:{permission}
     * VALUE 数据类型：String 菜单编号数组
     */
    String PERMISSION_MENU_ID_LIST = "permission_menu_ids";

    /**
     * OAuth2 客户端的缓存
     * <p>
     * KEY 格式：oauth_client:{id}
     * VALUE 数据类型：String 客户端信息
     */
    String OAUTH_CLIENT = "oauth_client";

    /**
     * 访问令牌的缓存
     * <p>
     * KEY 格式：oauth2_access_token:{token}
     * VALUE 数据类型：String 访问令牌信息 {@link OAuth2AccessTokenDO}
     * <p>
     * 由于动态过期时间，使用 RedisTemplate 操作
     */
    String OAUTH2_ACCESS_TOKEN = "oauth2_access_token:%s";

    /**
     * 站内信模版的缓存
     * <p>
     * KEY 格式：notify_template:{code}
     * VALUE 数据类型：String 模版信息
     */
    String NOTIFY_TEMPLATE = "notify_template";

    /**
     * 邮件账号的缓存
     * <p>
     * KEY 格式：mail_account:{id}
     * VALUE 数据类型：String 账号信息
     */
    String MAIL_ACCOUNT = "mail_account";

    /**
     * 邮件模版的缓存
     * <p>
     * KEY 格式：mail_template:{code}
     * VALUE 数据类型：String 模版信息
     */
    String MAIL_TEMPLATE = "mail_template";

    /**
     * 短信模版的缓存
     * <p>
     * KEY 格式：sms_template:{id}
     * VALUE 数据类型：String 模版信息
     */
    String SMS_TEMPLATE = "sms_template";

    /**
     * 短信验证码校验次数的缓存
     * <p>
     * KEY 格式：sms_code_validate_count:{id}
     * VALUE 数据类型：String 已预占的校验次数
     */
    String SMS_CODE_VALIDATE_COUNT = "sms_code_validate_count:%d";

    /**
     * 短信验证码 IP 每日发送数量的缓存
     * <p>
     * KEY 格式：sms_code_send_ip_count:{date}:{ip}
     * VALUE 数据类型：String 当日发送数量
     */
    String SMS_CODE_SEND_IP_COUNT = "sms_code_send_ip_count:%s:%s";

    /**
     * 短信验证码 IP 每小时发送数量的缓存
     * <p>
     * KEY 格式：sms_code_send_ip_hour_count:{yyyyMMddHH}:{ip}
     * VALUE 数据类型：String 当前小时发送数量
     */
    String SMS_CODE_SEND_IP_HOUR_COUNT = "sms_code_send_ip_hour_count:%s:%s";

    /**
     * 小程序订阅模版的缓存
     * <p>
     * KEY 格式：wxa_subscribe_template:{userType}
     * VALUE 数据类型：String 模版信息
     */
    String WXA_SUBSCRIBE_TEMPLATE = "wxa_subscribe_template";

}
