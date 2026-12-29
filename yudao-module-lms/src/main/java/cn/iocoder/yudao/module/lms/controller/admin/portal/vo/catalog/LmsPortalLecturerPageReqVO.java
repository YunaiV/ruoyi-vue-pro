package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心讲师分页 Request VO")
@Data
public class LmsPortalLecturerPageReqVO extends PageParam {

    @Schema(description = "讲师姓名，模糊匹配", example = "张老师")
    private String name;

}
