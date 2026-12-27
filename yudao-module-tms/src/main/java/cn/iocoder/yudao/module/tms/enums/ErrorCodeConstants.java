package cn.iocoder.yudao.module.tms.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * TMS 错误码枚举类
 *
 * TMS 系统，使用 1-061-000-000 段
 *
 * @author 芋道源码
 */
public interface ErrorCodeConstants {

    // ========== 货主 1-061-000-000 ==========
    ErrorCode CUSTOMER_NOT_EXISTS = new ErrorCode(1_061_000_000, "货主不存在");
    ErrorCode CUSTOMER_NAME_DUPLICATE = new ErrorCode(1_061_000_001, "已存在名称为【{}】的货主");
    ErrorCode CUSTOMER_CODE_DUPLICATE = new ErrorCode(1_061_000_002, "已存在编码为【{}】的货主");
    ErrorCode CUSTOMER_NOT_ENABLE = new ErrorCode(1_061_000_003, "货主【{}】已停用");
    ErrorCode CUSTOMER_DELETE_FAIL_USED = new ErrorCode(1_061_000_004, "货主已被{}使用，不能删除");
    ErrorCode ACCOUNT_PERIOD_DAYS_REQUIRED = new ErrorCode(1_061_000_005, "月结时，账期天数需要在 1~365 之间");
    ErrorCode CUSTOMER_ADDRESS_NOT_EXISTS = new ErrorCode(1_061_000_010, "常用地址不存在");
    ErrorCode CUSTOMER_ADDRESS_LOCATION_INVALID = new ErrorCode(1_061_000_011, "经度、纬度需要同时填写");
    ErrorCode AREA_NOT_EXISTS = new ErrorCode(1_061_000_012, "地区【{}】不存在");

    // ========== 协同账号 1-061-001-000 ==========
    ErrorCode PARTY_USER_NOT_EXISTS = new ErrorCode(1_061_001_000, "协同账号绑定不存在");
    ErrorCode PARTY_USER_TYPE_NOT_SUPPORT = new ErrorCode(1_061_001_001, "只支持绑定货主、司机的协同账号");
    ErrorCode PARTY_USER_USER_BOUND = new ErrorCode(1_061_001_002, "该系统账号已绑定其它协同方，请先解绑");
    ErrorCode PARTY_USER_ADMIN_FORBIDDEN = new ErrorCode(1_061_001_003, "超级管理员、租户管理员不能绑定为协同账号");
    ErrorCode PARTY_USER_DRIVER_BOUND = new ErrorCode(1_061_001_004, "该司机已绑定系统账号，请先解绑");
    ErrorCode PARTY_USER_ROLE_INVALID = new ErrorCode(1_061_001_005, "货主账号需要选择业务或财务角色");
    ErrorCode PARTY_USER_NO_BINDING = new ErrorCode(1_061_001_006, "当前账号没有有效的协同方绑定");
    ErrorCode PARTY_USER_INTERNAL_FORBIDDEN = new ErrorCode(1_061_001_007, "该账号已有 TMS 内部权限，请使用单独的协同账号");

    // ========== 承运商 1-061-002-000 ==========
    ErrorCode CARRIER_NOT_EXISTS = new ErrorCode(1_061_002_000, "承运商不存在");
    ErrorCode CARRIER_NAME_DUPLICATE = new ErrorCode(1_061_002_001, "已存在名称为【{}】的承运商");
    ErrorCode CARRIER_CODE_DUPLICATE = new ErrorCode(1_061_002_002, "已存在编码为【{}】的承运商");
    ErrorCode CARRIER_TAX_NO_DUPLICATE = new ErrorCode(1_061_002_003, "已存在统一社会信用代码为【{}】的承运商");
    ErrorCode CARRIER_BANK_INCOMPLETE = new ErrorCode(1_061_002_004, "收款户名、开户行、收款账号需要同时填写或同时为空");
    ErrorCode CARRIER_DELETE_FAIL_USED = new ErrorCode(1_061_002_005, "承运商已被{}使用，不能删除");
    ErrorCode CARRIER_NOT_ENABLE = new ErrorCode(1_061_002_006, "承运商【{}】已停用");

    // ========== 运力证照 1-061-003-000 ==========
    ErrorCode CERT_NOT_EXISTS = new ErrorCode(1_061_003_000, "证照不存在");
    ErrorCode CERT_TYPE_NOT_MATCH = new ErrorCode(1_061_003_001, "证照类型与归属对象不匹配");
    ErrorCode CERT_EXPIRE_DATE_REQUIRED = new ErrorCode(1_061_003_002, "非长期有效的证照，需要填写到期日期");
    ErrorCode CERT_DATE_INVALID = new ErrorCode(1_061_003_003, "生效日期不能晚于到期日期");
    ErrorCode CERT_OWNER_CHANGE_FORBIDDEN = new ErrorCode(1_061_003_004, "证照的归属对象、类型不能修改");
    ErrorCode CERT_DELETE_FAIL_EXPIRED = new ErrorCode(1_061_003_005, "已过期的证照不能删除，请先续期或更正日期");
    ErrorCode CERT_TRAILER_INSURANCE_FORBIDDEN = new ErrorCode(1_061_003_006, "挂车不需要录入保险");

    // ========== 车辆 1-061-004-000 ==========
    ErrorCode VEHICLE_NOT_EXISTS = new ErrorCode(1_061_004_000, "车辆不存在");
    ErrorCode VEHICLE_PLATE_NO_DUPLICATE = new ErrorCode(1_061_004_001, "已存在车牌号为【{}】的车辆");
    ErrorCode VEHICLE_CARRIER_REQUIRED = new ErrorCode(1_061_004_002, "外协时，需要选择承运商");
    ErrorCode VEHICLE_LOAD_WEIGHT_REQUIRED = new ErrorCode(1_061_004_003, "核载吨位需要大于 0");
    ErrorCode VEHICLE_DEFAULT_TRAILER_INVALID = new ErrorCode(1_061_004_004, "只有牵引车可以设置默认挂车，且挂车需要已启用");
    ErrorCode VEHICLE_CATEGORY_CHANGE_FORBIDDEN = new ErrorCode(1_061_004_005, "车辆已被派车单或默认挂车引用，不能修改类别");
    ErrorCode VEHICLE_RUNNING_FORBIDDEN = new ErrorCode(1_061_004_006, "车辆正在运输中，不能修改归属或停用");
    ErrorCode VEHICLE_DELETE_FAIL_USED = new ErrorCode(1_061_004_007, "车辆已被{}使用，不能删除");

    // ========== 司机 1-061-005-000 ==========
    ErrorCode DRIVER_NOT_EXISTS = new ErrorCode(1_061_005_000, "司机不存在");
    ErrorCode DRIVER_MOBILE_DUPLICATE = new ErrorCode(1_061_005_001, "已存在手机号为【{}】的司机");
    ErrorCode DRIVER_ID_CARD_NO_DUPLICATE = new ErrorCode(1_061_005_002, "已存在相同身份证号的司机");
    ErrorCode DRIVER_DEFAULT_VEHICLE_INVALID = new ErrorCode(1_061_005_003, "默认车辆需要是归属一致且已启用的主车");
    ErrorCode DRIVER_RUNNING_FORBIDDEN = new ErrorCode(1_061_005_004, "司机正在运输中，不能修改归属或停用");
    ErrorCode DRIVER_DELETE_FAIL_USED = new ErrorCode(1_061_005_005, "司机已被{}使用，不能删除");

    // ========== 运输订单 1-061-010-000 ==========
    ErrorCode ORDER_NOT_EXISTS = new ErrorCode(1_061_010_000, "运输订单不存在");
    ErrorCode ORDER_ITEM_MEASURE_REQUIRED = new ErrorCode(1_061_010_001, "货物明细的主计量合计需要大于 0");
    ErrorCode ORDER_TIME_INVALID = new ErrorCode(1_061_010_002, "要求送达时间不能早于要求提货时间");
    ErrorCode ORDER_ACCEPT_FAIL_STATUS = new ErrorCode(1_061_010_005, "只有待受理的订单可以受理");
    ErrorCode ORDER_CANCEL_FAIL_STATUS = new ErrorCode(1_061_010_006, "只有待受理、待调度的订单可以取消，部分调度的订单可以结清余量");
    ErrorCode ORDER_DELETE_FAIL_STATUS = new ErrorCode(1_061_010_007, "只有未派车、未入账、没有异常的订单可以删除");
    ErrorCode ORDER_CONCURRENT_UPDATE = new ErrorCode(1_061_010_008, "订单已被他人处理，请刷新后重试");
    ErrorCode ORDER_FEE_BILLED = new ErrorCode(1_061_010_009, "订单费用已入账，不能修改运费或取消");
    ErrorCode ORDER_REMAINING_NOT_ENOUGH = new ErrorCode(1_061_010_010, "订单【{}】的剩余可派量不足");
    ErrorCode ORDER_IMPORT_LIST_IS_EMPTY = new ErrorCode(1_061_010_011, "导入的订单数据不能为空");
    ErrorCode ORDER_IMPORT_COUNT_EXCEED = new ErrorCode(1_061_010_012, "单次最多导入 {} 行");
    ErrorCode ORDER_COUNT_MEASURE_INVALID = new ErrorCode(1_061_010_013, "主计量为件数时，数量需要是整数");
    ErrorCode ORDER_AGREEMENT_INVALID = new ErrorCode(1_061_010_014, "应收价格协议不属于该货主");
    ErrorCode ORDER_BULK_MEASURE_INVALID = new ErrorCode(1_061_010_015, "大宗订单的主计量需要是重量");
    ErrorCode ORDER_CUSTOMER_CHANGE_FORBIDDEN = new ErrorCode(1_061_010_016, "货主自建的订单不能更换货主");
    ErrorCode ORDER_CANCEL_FAIL_TRIP = new ErrorCode(1_061_010_017, "订单存在有效的派车单【{}】，不能取消，请先作废派车单；仅放弃未派量时，请结清余量");

    // ========== 价格协议 1-061-011-000 ==========
    ErrorCode PRICE_AGREEMENT_NOT_EXISTS = new ErrorCode(1_061_011_000, "价格协议不存在");
    ErrorCode PRICE_AGREEMENT_DATE_INVALID = new ErrorCode(1_061_011_001, "生效结束日期不能早于开始日期");
    ErrorCode PRICE_AGREEMENT_ENABLED_FORBIDDEN = new ErrorCode(1_061_011_002, "协议已启用过，不能修改或删除，请创建新版本");
    ErrorCode PRICE_AGREEMENT_NO_DUPLICATE = new ErrorCode(1_061_011_003, "已存在编号为【{}】的价格协议");
    ErrorCode PRICE_AGREEMENT_OVERLAP = new ErrorCode(1_061_011_004, "与已启用的协议【{}】生效日期重叠");
    ErrorCode PRICE_AGREEMENT_VERSION_NOT_ENABLED = new ErrorCode(1_061_011_005, "协议尚未启用过，请直接修改");
    ErrorCode PRICE_AGREEMENT_TIER_INVALID = new ErrorCode(1_061_011_006, "第 {} 组明细的阶梯需要从 0 开始、首尾相接，且只有最后一档可以不封顶");
    ErrorCode PRICE_AGREEMENT_PRICE_TYPE_MIXED = new ErrorCode(1_061_011_007, "第 {} 组明细只能使用同一种计价方式");
    ErrorCode PRICE_AGREEMENT_FIXED_TIER_FORBIDDEN = new ErrorCode(1_061_011_008, "一口价不能设置阶梯");
    ErrorCode PRICE_AGREEMENT_NOT_MATCH = new ErrorCode(1_061_011_009, "没有匹配到有效的价格协议");
    ErrorCode PRICE_AGREEMENT_ITEM_NOT_MATCH = new ErrorCode(1_061_011_010, "价格协议【{}】没有匹配的线路或阶梯");
    ErrorCode PRICE_AGREEMENT_MEASURE_REQUIRED = new ErrorCode(1_061_011_011, "缺少计价所需的{}");
    ErrorCode PRICE_AGREEMENT_PAYABLE_AREA_REQUIRED = new ErrorCode(1_061_011_012, "派车单缺少装货站或卸货站，不能试算");
    ErrorCode PRICE_AGREEMENT_SELF_OPERATED = new ErrorCode(1_061_011_013, "自营车次没有承运商，不能按协议试算");

    // ========== 派车单 1-061-020-000 ==========
    ErrorCode TRIP_NOT_EXISTS = new ErrorCode(1_061_020_000, "派车单不存在");
    ErrorCode TRIP_CHECK_FAIL = new ErrorCode(1_061_020_001, "派车校验未通过：{}");
    ErrorCode TRIP_WARNING_NOT_CONFIRMED = new ErrorCode(1_061_020_002, "存在需要确认的提醒：{}");
    ErrorCode TRIP_ORDER_NOT_DISPATCHABLE = new ErrorCode(1_061_020_003, "订单【{}】当前状态不能派车");
    ErrorCode TRIP_ORDER_DUPLICATE = new ErrorCode(1_061_020_004, "同一订单不能重复配载到一辆车");
    ErrorCode TRIP_STOP_INVALID = new ErrorCode(1_061_020_005, "订单【{}】需要恰好一个装货站和一个卸货站，且先装后卸");
    ErrorCode TRIP_SPLIT_ONLY_BULK = new ErrorCode(1_061_020_006, "只有大宗订单可以一单拆多车");
    ErrorCode TRIP_STATUS_NOT_ALLOW = new ErrorCode(1_061_020_007, "派车单当前状态为【{}】，不能{}");
    ErrorCode TRIP_STOP_NOT_EXISTS = new ErrorCode(1_061_020_008, "经停站不存在");
    ErrorCode TRIP_STOP_STATUS_NOT_ALLOW = new ErrorCode(1_061_020_009, "经停站当前状态不能{}");
    ErrorCode TRIP_STOP_SKIP_NOT_CONFIRMED = new ErrorCode(1_061_020_010, "前面还有未完成的站点，请确认是否跳站");
    ErrorCode TRIP_STOP_ANOTHER_ARRIVED = new ErrorCode(1_061_020_011, "已有其它站点到达未完成，请先完成该站");
    ErrorCode TRIP_STOP_LOAD_NOT_FINISHED = new ErrorCode(1_061_020_012, "卸货站的订单尚未全部装货");
    ErrorCode TRIP_RUNNING_CONFLICT = new ErrorCode(1_061_020_013, "{}存在运输中的派车单【{}】，不能发车");
    ErrorCode TRIP_REASSIGN_CARRIER_FORBIDDEN = new ErrorCode(1_061_020_014, "存在未作废的应付费用，不能更换承运商");
    ErrorCode TRIP_COST_FROZEN = new ErrorCode(1_061_020_015, "派车单的共享应付已入账，成本已冻结");
    ErrorCode TRIP_CANCEL_FAIL_LOADED = new ErrorCode(1_061_020_016, "已有装货站完成，不能作废");
    ErrorCode TRIP_CANCEL_FAIL_BILLED = new ErrorCode(1_061_020_017, "应付费用已入账，不能作废");
    ErrorCode TRIP_UPDATE_LOADED_AUDITED = new ErrorCode(1_061_020_018, "订单【{}】的回单已核收，不能修正实装量");
    ErrorCode TRIP_ORDER_NOT_EXISTS = new ErrorCode(1_061_020_019, "订单不在该派车单中");
    ErrorCode TRIP_LOADED_MEASURE_REQUIRED = new ErrorCode(1_061_020_022, "订单【{}】的实装量需要大于 0");
    ErrorCode TRIP_DELETE_FAIL_FEE_TYPE = new ErrorCode(1_061_020_023, "该费用不是派车单的共享应付");
    ErrorCode TRIP_CANCEL_FAIL_EXCEPTION = new ErrorCode(1_061_020_024, "派车单存在未关闭的异常，不能作废");

    // ========== 在途跟踪 1-061-030-000 ==========
    ErrorCode TRACK_EVENT_TIME_INVALID = new ErrorCode(1_061_030_000, "发生时间不能晚于当前时间 5 分钟以上");
    ErrorCode TRACK_EVENT_REMARK_REQUIRED = new ErrorCode(1_061_030_001, "调度代操作需要填写备注");
    ErrorCode TRACK_EVENT_REQUEST_DUPLICATE = new ErrorCode(1_061_030_002, "幂等号已被其它操作使用");
    ErrorCode TRACK_EVENT_TYPE_NOT_SUPPORT = new ErrorCode(1_061_030_003, "签收请使用签收登记");
    ErrorCode TRACK_EVENT_NO_NEXT_STOP = new ErrorCode(1_061_030_004, "没有可以操作的{}站");
    ErrorCode TRACK_SIGN_NOT_LOADED = new ErrorCode(1_061_030_005, "订单尚未装货，不能签收");
    ErrorCode TRACK_SIGN_DUPLICATE = new ErrorCode(1_061_030_006, "订单已签收，不能重复签收");
    ErrorCode TRACK_LOCATION_INVALID = new ErrorCode(1_061_030_007, "经度、纬度需要同时填写");

    // ========== 回单 1-061-031-000 ==========
    ErrorCode RECEIPT_NOT_EXISTS = new ErrorCode(1_061_031_000, "回单不存在");
    ErrorCode RECEIPT_UPLOAD_FAIL_STATUS = new ErrorCode(1_061_031_001, "只有待上传、已驳回的回单可以上传");
    ErrorCode RECEIPT_AUDIT_FAIL_STATUS = new ErrorCode(1_061_031_002, "只有待核收的回单可以核收或驳回");
    ErrorCode RECEIPT_CANCEL_CONFIRM_FAIL_STATUS = new ErrorCode(1_061_031_003, "只有已核收、豁免放行的回单可以反核收");
    ErrorCode RECEIPT_EXEMPT_FAIL_STATUS = new ErrorCode(1_061_031_004, "已核收、已豁免的回单不能豁免放行");
    ErrorCode RECEIPT_BULK_WEIGHT_REQUIRED = new ErrorCode(1_061_031_005, "大宗回单需要磅单照片、装货净重、实收净重和允许损耗率");
    ErrorCode RECEIPT_LOSS_HANDLE_REQUIRED = new ErrorCode(1_061_031_006, "可扣亏吨 {} 吨，请选择转短少异常或免扣");
    ErrorCode RECEIPT_LOSS_EXEMPT_REMARK_REQUIRED = new ErrorCode(1_061_031_007, "免扣亏吨需要填写审核意见");
    ErrorCode RECEIPT_FEE_BILLED = new ErrorCode(1_061_031_008, "关联费用已入账，不能反核收");
    ErrorCode RECEIPT_BULK_PRICE_REQUIRED = new ErrorCode(1_061_031_009, "大宗订单【{}】没有应收报价，不能核收生成应收");
    ErrorCode RECEIPT_PAPER_STATUS_INVALID = new ErrorCode(1_061_031_010, "回单【{}】的纸质状态不能{}");
    ErrorCode RECEIPT_CONCURRENT_UPDATE = new ErrorCode(1_061_031_011, "回单已被他人处理，请刷新后重试");
    ErrorCode RECEIPT_PAPER_TIME_INVALID = new ErrorCode(1_061_031_012, "纸质签收时间不能早于寄出时间");

    // ========== 异常理赔 1-061-032-000 ==========
    ErrorCode EXCEPTION_NOT_EXISTS = new ErrorCode(1_061_032_000, "异常单不存在");
    ErrorCode EXCEPTION_TARGET_REQUIRED = new ErrorCode(1_061_032_001, "异常单需要关联订单或派车单");
    ErrorCode EXCEPTION_FILE_REQUIRED = new ErrorCode(1_061_032_002, "货损、短少需要至少上传 1 张照片");
    ErrorCode EXCEPTION_TYPE_NOT_SUPPORT = new ErrorCode(1_061_032_003, "不能直接新建该类型的异常");
    ErrorCode EXCEPTION_STATUS_NOT_ALLOW = new ErrorCode(1_061_032_004, "异常单已被处理，请刷新后重试");
    ErrorCode EXCEPTION_LIABLE_NOT_ALLOW = new ErrorCode(1_061_032_005, "该异常类型不支持所选责任方");
    ErrorCode EXCEPTION_AMOUNT_INVALID = new ErrorCode(1_061_032_006, "定责金额不符合规则：{}");
    ErrorCode EXCEPTION_ORDER_REQUIRED = new ErrorCode(1_061_032_007, "车次有多个订单，请选择异常归属的订单，或确认无法定位到订单");
    ErrorCode EXCEPTION_ORDER_NOT_IN_TRIP = new ErrorCode(1_061_032_008, "订单不在该派车单中");
    ErrorCode EXCEPTION_FEE_BILLED = new ErrorCode(1_061_032_009, "关联费用已入账，不能撤销，请使用冲正");
    ErrorCode EXCEPTION_FEE_NOT_BILLED = new ErrorCode(1_061_032_010, "关联费用未入账，请直接撤销定责");
    ErrorCode EXCEPTION_REVERSED = new ErrorCode(1_061_032_011, "异常单已被冲正");
    ErrorCode EXCEPTION_REVERSE_FORBIDDEN = new ErrorCode(1_061_032_012, "冲正单不能再次冲正或撤销");
    ErrorCode EXCEPTION_LIABLE_MISSING = new ErrorCode(1_061_032_013, "异常单没有锁定的{}，不能选择该责任方");
    ErrorCode EXCEPTION_SHORTAGE_ADJUDICATED = new ErrorCode(1_061_032_014, "短少异常【{}】已定责，请先撤销定责；费用已入账时，请先冲正");

    // ========== 费用流水 1-061-040-000 ==========
    ErrorCode FEE_NOT_EXISTS = new ErrorCode(1_061_040_000, "费用不存在");
    ErrorCode FEE_UPDATE_FAIL_SOURCE = new ErrorCode(1_061_040_001, "只有人工录入的费用可以修改或删除");
    ErrorCode FEE_BILLED = new ErrorCode(1_061_040_002, "费用已入账，不能修改或删除");
    ErrorCode FEE_AMOUNT_ZERO = new ErrorCode(1_061_040_003, "费用金额不能为 0");
    ErrorCode FEE_RECEIVABLE_ORDER_REQUIRED = new ErrorCode(1_061_040_004, "应收费用只能归属到订单");
    ErrorCode FEE_PAYABLE_TARGET_INVALID = new ErrorCode(1_061_040_005, "应付费用需要在订单、派车单中选择其一");
    ErrorCode FEE_PARTY_INVALID = new ErrorCode(1_061_040_006, "往来方不正确");
    ErrorCode FEE_TARGET_CANCELED = new ErrorCode(1_061_040_007, "所选订单或派车单已取消，不能录入费用");

    // ========== 对账单 1-061-041-000 ==========
    ErrorCode STATEMENT_NOT_EXISTS = new ErrorCode(1_061_041_000, "对账单不存在");
    ErrorCode STATEMENT_NOT_DRAFT = new ErrorCode(1_061_041_001, "只有草稿状态的对账单可以操作");
    ErrorCode STATEMENT_PERIOD_INVALID = new ErrorCode(1_061_041_002, "账期截止日期不能早于开始日期或原截止日期");
    ErrorCode STATEMENT_FEE_NOT_AVAILABLE = new ErrorCode(1_061_041_003, "部分费用已入账或已变更，请刷新后重试");
    ErrorCode STATEMENT_FEE_PARTY_MISMATCH = new ErrorCode(1_061_041_004, "费用的方向、往来方或发生日期与对账单不一致");
    ErrorCode STATEMENT_FEE_RECEIPT_NOT_AUDITED = new ErrorCode(1_061_041_005, "费用【{}】的回单未核收，不能入账");
    ErrorCode STATEMENT_ITEM_NOT_EXISTS = new ErrorCode(1_061_041_006, "对账单明细不存在");
    ErrorCode STATEMENT_NET_AMOUNT_CHANGED = new ErrorCode(1_061_041_007, "对账单金额已变化，请刷新后重新确认");
    ErrorCode STATEMENT_NET_AMOUNT_NEGATIVE = new ErrorCode(1_061_041_008, "对账单净额为负数，不能确认");
    ErrorCode STATEMENT_ITEM_EMPTY = new ErrorCode(1_061_041_009, "对账单没有费用明细，不能确认");
    ErrorCode STATEMENT_NOT_CONFIRMED = new ErrorCode(1_061_041_010, "只有已确认的对账单可以操作");
    ErrorCode STATEMENT_UNCONFIRM_FAIL_PAID = new ErrorCode(1_061_041_011, "对账单已有核销，不能反确认");
    ErrorCode STATEMENT_CUSTOMER_DISPUTED = new ErrorCode(1_061_041_012, "货主有异议，需要处理后重新推送");
    ErrorCode STATEMENT_ADJUST_ZERO = new ErrorCode(1_061_041_013, "调差金额不能为 0");
    ErrorCode STATEMENT_PUSH_ONLY_RECEIVABLE = new ErrorCode(1_061_041_014, "只有货主的应收对账单可以推送或代确认");
    ErrorCode STATEMENT_PUSH_FAIL_STATUS = new ErrorCode(1_061_041_015, "对账单当前的货主确认状态不能推送");
    ErrorCode STATEMENT_PROXY_CONFIRM_FAIL_STATUS = new ErrorCode(1_061_041_016, "货主已确认或有异议的对账单不能代确认");
    ErrorCode STATEMENT_QUICK_SETTLE_INVALID = new ErrorCode(1_061_041_017, "一单一结的费用需要属于同一方向、同一往来方");
    ErrorCode STATEMENT_VERSION_CHANGED = new ErrorCode(1_061_041_018, "对账单已更新，请刷新后重试");
    ErrorCode STATEMENT_PORTAL_STATUS_INVALID = new ErrorCode(1_061_041_019, "对账单当前状态不能确认或提出异议");

    // ========== 收付款 1-061-042-000 ==========
    ErrorCode PAYMENT_NOT_EXISTS = new ErrorCode(1_061_042_000, "收付款单不存在");
    ErrorCode PAYMENT_AMOUNT_NOT_MATCH = new ErrorCode(1_061_042_001, "核销金额合计【{}】与收付金额【{}】不一致");
    ErrorCode PAYMENT_STATEMENT_DUPLICATE = new ErrorCode(1_061_042_002, "核销明细中存在重复的对账单");
    ErrorCode PAYMENT_STATEMENT_MISMATCH = new ErrorCode(1_061_042_003, "对账单【{}】的方向或往来方与收付款单不一致");
    ErrorCode PAYMENT_STATEMENT_NOT_SETTLEABLE = new ErrorCode(1_061_042_004, "对账单【{}】未确认、余额不足或已被他人核销，请刷新后重试");
    ErrorCode PAYMENT_VOIDED = new ErrorCode(1_061_042_005, "收付款单已作废");
    ErrorCode PAYMENT_TIME_INVALID = new ErrorCode(1_061_042_006, "收付时间不能晚于当前时间");

    // ========== 门户 1-061-050-000 ==========
    ErrorCode PORTAL_FILE_TOKEN_INVALID = new ErrorCode(1_061_050_000, "文件凭证不存在或已使用，请重新上传");
    ErrorCode PORTAL_FILE_INVALID = new ErrorCode(1_061_050_001, "只支持上传不超过 {} MB 的 jpg、jpeg、png、pdf 文件");
    ErrorCode PORTAL_FILE_NOT_EXISTS = new ErrorCode(1_061_050_002, "文件不存在");
    ErrorCode PORTAL_ORDER_ADDRESS_INCOMPLETE = new ErrorCode(1_061_050_003, "请完整填写{}的单位、电话、地区和详细地址");
    ErrorCode PORTAL_STOP_SKIP_FORBIDDEN = new ErrorCode(1_061_050_005, "请按顺序完成前面的站点");
    ErrorCode PORTAL_PHOTO_NOT_ENOUGH = new ErrorCode(1_061_050_006, "至少需要上传 {} 张照片");
    ErrorCode PORTAL_EXCEPTION_FIELD_REQUIRED = new ErrorCode(1_061_050_007, "请填写{}");
    ErrorCode PORTAL_EXCEPTION_QUANTITY_EXCEED = new ErrorCode(1_061_050_008, "受影响件数不能超过装载件数");
    ErrorCode PORTAL_TRIP_FINISHED_TIMEOUT = new ErrorCode(1_061_050_009, "车次完成已超过 24 小时，请联系调度处理");
    ErrorCode PORTAL_DETENTION_FINISHED = new ErrorCode(1_061_050_010, "压车已结束或异常已处理");
    ErrorCode PORTAL_REQUEST_PROCESSING = new ErrorCode(1_061_050_011, "请求正在处理中，请稍后刷新查看");

}
