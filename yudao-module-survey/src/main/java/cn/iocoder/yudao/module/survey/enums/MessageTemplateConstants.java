package cn.iocoder.yudao.module.survey.enums;

/**
 * 问卷消息模板常量
 *
 * @author 芋道源码
 */
public interface MessageTemplateConstants {

    // ======================= 邮件模板 =======================

    String MAIL_OWNER_NEW_RESPONSE = "survey_owner_new_response"; // 新答卷通知负责人
    String MAIL_INVITE = "survey_invite_mail"; // 填写邀请
    String MAIL_REMIND = "survey_remind_mail"; // 催填

    // ======================= 站内信模板 =======================

    String NOTIFY_REMIND = "survey_remind_notify"; // 催填

}
