package cn.iocoder.yudao.module.survey.service.survey.bo;

import lombok.Data;

// TODO @AI：是不是应该有 req res 这种噢？
/**
 * 待发送的邀请邮件
 *
 * @author 芋道源码
 */
@Data
public class SurveyMailBO {

    /**
     * 收件邮箱
     */
    private String mail;
    /**
     * 收件人姓名
     */
    private String name;
    /**
     * 填报地址
     */
    private String url;

}
