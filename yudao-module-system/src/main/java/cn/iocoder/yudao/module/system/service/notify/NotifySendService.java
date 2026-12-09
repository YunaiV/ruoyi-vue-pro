package cn.iocoder.yudao.module.system.service.notify;

import java.util.List;
import java.util.Map;

/**
 * 站内信发送 Service 接口
 *
 * @author xrcoder
 */
public interface NotifySendService {

    /**
     * 发送单条站内信给管理后台的用户
     *
     * @param userId 用户编号
     * @param templateCode 站内信模板编码
     * @param templateParams 站内信模板参数
     * @return 站内信编号；模板关闭时不发送，返回 null
     */
    Long sendSingleNotifyToAdmin(Long userId,
                                 String templateCode, Map<String, Object> templateParams);

    /**
     * 发送单条站内信给用户 APP 的用户
     *
     * @param userId 用户编号
     * @param templateCode 站内信模板编码
     * @param templateParams 站内信模板参数
     * @return 站内信编号；模板关闭时不发送，返回 null
     */
    Long sendSingleNotifyToMember(Long userId,
                                  String templateCode, Map<String, Object> templateParams);

    /**
     * 发送单条站内信给用户
     *
     * @param userId 用户编号
     * @param userType 用户类型
     * @param templateCode 站内信模板编码
     * @param templateParams 站内信模板参数
     * @return 站内信编号；模板关闭时不发送，返回 null
     */
    Long sendSingleNotify(Long userId, Integer userType,
                          String templateCode, Map<String, Object> templateParams);

    /**
     * 批量发送站内信，暂未实现，调用时抛出 {@link UnsupportedOperationException}
     */
    default void sendBatchNotify(List<String> mobiles, List<Long> userIds, Integer userType,
                                 String templateCode, Map<String, Object> templateParams) {
        throw new UnsupportedOperationException("暂时不支持该操作，感兴趣可以实现该功能哟！");
    }

}
