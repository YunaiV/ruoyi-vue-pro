package cn.iocoder.yudao.module.system.api.mail;

import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;

import jakarta.validation.Valid;

/**
 * 邮件发送 API 接口
 *
 * @author 芋道源码
 */
public interface MailSendApi {

    /**
     * 发送单条邮件给 Admin 用户
     *
     * userId 非空时，加载对应 Admin 的邮箱，合并到收件邮箱
     *
     * @param reqDTO 发送请求
     * @return 发送日志编号
     */
    Long sendSingleMailToAdmin(@Valid MailSendSingleToUserReqDTO reqDTO);

    /**
     * 发送单条邮件给 Member 用户
     *
     * userId 非空时，加载对应 Member 的邮箱，合并到收件邮箱
     *
     * @param reqDTO 发送请求
     * @return 发送日志编号
     */
    Long sendSingleMailToMember(@Valid MailSendSingleToUserReqDTO reqDTO);

    /**
     * 校验邮件模版存在且启用
     *
     * @param code 模版编码
     */
    void validateMailTemplateEnabled(String code);

}
