package cn.iocoder.yudao.module.mp.controller.admin.account.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 公众号账号分页 Request VO")
@Data
public class MpAccountPageReqVO extends PageParam {

    @Schema(description = "公众号名称，模糊匹配", example = "芋道源码")
    private String name;

    @Schema(description = "公众号账号，模糊匹配", example = "yudaoyuanma")
    private String account;

    @Schema(description = "公众号 appId，模糊匹配", example = "wx5b23ba7a5589ecbb")
    private String appId;

}
