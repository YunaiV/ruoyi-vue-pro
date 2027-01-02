package cn.iocoder.yudao.module.survey.dal.redis;

/**
 * 问卷 Redis Key 枚举类
 *
 * @author 芋道源码
 */
public interface RedisKeyConstants {

    /**
     * 单 IP 在固定周期内的提交次数
     *
     * KEY 格式：survey:ip_limit:{surveyId}:{period}:{周期开始时间}:{ip}
     * VALUE 数据类型：String 次数
     * 过期时间：一个周期；不限周期时为 30 天，过期后从数据库恢复
     */
    String IP_LIMIT = "survey:ip_limit:%d:%d:%s:%s";

    /**
     * 单设备在固定周期内的提交次数
     *
     * KEY 格式：survey:device_limit:{surveyId}:{period}:{周期开始时间}:{deviceId}
     * VALUE 数据类型：String 次数
     * 过期时间：一个周期；不限周期时为 365 天。设备标识没有落库，过期后重新计数
     */
    String DEVICE_LIMIT = "survey:device_limit:%d:%d:%s:%s";

    /**
     * 单微信号在固定周期内的提交次数
     *
     * KEY 格式：survey:wechat_limit:{surveyId}:{period}:{周期开始时间}:{问卷编号与 openid 的 SHA-256 摘要}
     * VALUE 数据类型：String 次数
     * 过期时间：一个周期；不限周期时为 365 天。匿名答卷不保存微信身份，过期后重新计数
     */
    String WECHAT_LIMIT = "survey:wechat_limit:%d:%d:%s:%s";

    /**
     * 访问密码、查询密码、数据同步 API 密钥、公开统计报表密码等凭证的校验失败次数，以及发送短信、上传附件的次数
     *
     * KEY 格式：survey:share_fail:{scene}:{对象}
     * VALUE 数据类型：String 次数
     * 过期时间：由场景决定，校验凭证与发送短信为 15 分钟，上传附件为 1 分钟
     */
    String SHARE_FAIL = "survey:share_fail:%s:%s";

    /**
     * 免登分享的访问凭证，公开填报、微信授权、公开查询、公开统计报表共用，按场景隔离
     *
     * KEY 格式：survey:share_token:{token}
     * VALUE 数据类型：String 会话 JSON，包含场景、租户、问卷、身份与访问设置指纹，不包含明文密码
     * 过期时间：24 小时，每次使用重新计算
     */
    String SHARE_TOKEN = "survey:share_token:%s";

    /**
     * 草稿预览码
     *
     * KEY 格式：survey:preview_code:{code}
     * VALUE 数据类型：String 格式为 {tenantId}:{surveyId}
     * 过期时间：30 分钟
     */
    String PREVIEW_CODE = "survey:preview_code:%s";

    /**
     * 填写人在云端暂存的答卷草稿
     *
     * KEY 格式：survey:answer_draft:{surveyId}:{填写人标识}，标识为 u:{userId}、r:{respondentId} 或 wx:{openid 摘要}
     * VALUE 数据类型：String 草稿 JSON，包含版本号、答案、作答用时与保存时间
     * 过期时间：7 天，每次暂存重新计算
     */
    String ANSWER_DRAFT = "survey:answer_draft:%d:%s";

    /**
     * 填写人首次打开表单的时间，用于在服务端确认作答用时；仅问卷设置了答题限时或最短答题时长时记录
     *
     * KEY 格式：survey:answer_open_time:{surveyId}:{填写人标识}，标识为 u:{userId}、r:{respondentId}、w:{openid 摘要} 或 d:{deviceId}
     * VALUE 数据类型：String 毫秒时间戳
     * 过期时间：24 小时加上答题限时，重复打开不续期；提交成功后删除
     */
    String ANSWER_OPEN_TIME = "survey:answer_open_time:%d:%s";

    /**
     * 填写人的卷内随机抽题结果，刷新页面后不换题
     *
     * KEY 格式：survey:draw_pool:{surveyId}:{填写人标识}，标识与首次打开时间一致
     * VALUE 数据类型：String 抽题结果 JSON，包含版本号与抽中的题目 Key
     * 过期时间：24 小时，再次打开时重新计算；提交成功后删除
     */
    String DRAW_POOL = "survey:draw_pool:%d:%s";

    /**
     * 单个问卷累计上传的附件大小
     *
     * KEY 格式：survey:upload_size:{surveyId}
     * VALUE 数据类型：String 字节数
     * 过期时间：不过期，彻底删除问卷时删除
     */
    String UPLOAD_SIZE = "survey:upload_size:%d";

    /**
     * 外部接口返回的题目选项
     *
     * KEY 格式：survey:http_options:{接口配置的 SHA-256 摘要}
     * VALUE 数据类型：String 选项列表 JSON
     * 过期时间：60 秒
     */
    String HTTP_OPTIONS = "survey:http_options:%s";

    /**
     * 外部接口的选项拉取失败标记，存在时直接使用兜底快照
     *
     * KEY 格式：survey:http_options_fail:{接口配置的 SHA-256 摘要}
     * VALUE 数据类型：String 固定为 1
     * 过期时间：10 秒
     */
    String HTTP_OPTIONS_FAIL = "survey:http_options_fail:%s";

    /**
     * 单个 IP、单个用户或单个问卷的 OCR 识别次数，用于限频
     *
     * KEY 格式：survey:ocr_rate:{ip:客户端 IP、user:用户编号 或 survey:问卷编号}
     * VALUE 数据类型：String 次数
     * 过期时间：60 秒，从首次识别开始计算
     */
    String OCR_RATE_LIMIT = "survey:ocr_rate:%s";

}
