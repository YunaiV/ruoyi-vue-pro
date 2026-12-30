package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端电子回单 Response VO")
@Data
public class ShipperPortalPodRespVO {

    @Schema(description = "回单附件编号", example = "1024-0")
    private String podId;

    @Schema(description = "文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "签收回单1.jpg")
    private String fileName;

    @Schema(description = "文件类型", example = "jpg")
    private String fileType;

    @Schema(description = "签收人", example = "李经理")
    private String signerName;

    @Schema(description = "签收时间")
    private LocalDateTime signTime;

    @Schema(description = "批次序号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer batchIndex;

    @Schema(description = "是否可下载", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean downloadable;

    @Schema(description = "状态说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "回单审核中")
    private String statusName;

}
