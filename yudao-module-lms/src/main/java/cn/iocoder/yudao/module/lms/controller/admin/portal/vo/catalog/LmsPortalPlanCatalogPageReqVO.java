package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 开放报名计划分页 Request VO")
@Data
public class LmsPortalPlanCatalogPageReqVO extends PageParam {

    @Schema(description = "计划名称，模糊匹配", example = "新员工")
    private String name;

}
