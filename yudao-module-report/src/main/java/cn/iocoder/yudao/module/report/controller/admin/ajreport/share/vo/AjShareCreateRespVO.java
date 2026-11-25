package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AJ 报表分享创建 Response VO；分享码（password）只在这里返回一次")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjShareCreateRespVO {

    @Schema(description = "分享编码", example = "aB3dE5gH")
    private String code;

    @Schema(description = "分享链接：应用内路径，前端按当前站点和部署路径补全为完整地址", example = "/report/aj/share-link/aB3dE5gH")
    private String url;

    @Schema(description = "分享码（4 位口令），没有设置时为 null；仅此一次返回，之后任何接口都不再返回", example = "a1b2")
    private String password;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

}
