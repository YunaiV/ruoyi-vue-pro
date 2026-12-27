package cn.iocoder.yudao.module.lms.util;

import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * LMS 站内信工具类
 *
 * @author 芋道源码
 */
@Slf4j
public class LmsNotifyUtils {

    // TODO @AI：lombok；
    private LmsNotifyUtils() {
    }

    // TODO @AI：自己 try catch，不要封装；
    /**
     * 发送站内信；发送失败只记录日志，不影响业务
     *
     * @param notifyMessageSendApi 站内信发送 API
     * @param userId               接收人用户编号
     * @param templateCode         站内信模板编码
     * @param templateParams       站内信模板参数
     * @return 是否发送成功；模板停用时返回 false
     */
    public static boolean sendMessageQuietly(NotifyMessageSendApi notifyMessageSendApi, Long userId,
                                             String templateCode, Map<String, Object> templateParams) {
        try {
            NotifySendSingleToUserReqDTO reqDTO = new NotifySendSingleToUserReqDTO();
            reqDTO.setUserId(userId);
            reqDTO.setTemplateCode(templateCode);
            reqDTO.setTemplateParams(templateParams);
            // 模板停用时返回 null，此时没有真正发送
            return notifyMessageSendApi.sendSingleMessageToAdmin(reqDTO) != null;
        } catch (Exception ex) {
            log.error("[sendMessageQuietly][用户({}) 模板({}) 发送站内信失败]", userId, templateCode, ex);
            return false;
        }
    }

}
