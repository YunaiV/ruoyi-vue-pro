-- TMS 运输管理系统：建表、字典与菜单。先导入 ruoyi-vue-pro.sql，再执行本文件。

SET NAMES utf8mb4;

-- ----------------------------
-- 业务表
-- ----------------------------
-- ==============================================================================
-- yudao-module-tms 全量 22 张纯 B2B 物理表冻结 DDL（MySQL 8 & H2 2.3 零差异）
-- 已完成 7 模型全链路总装体检 + 6 条业务终极拍板（2026-12-24 冻结版）
-- 0 del_uid · 0 CHECK · 0 物理外键 · 金额统一 BIGINT(分) · 重量统一 吨 DECIMAL(12,3)
-- ==============================================================================

CREATE TABLE tms_order (
  id                    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '订单主键',
  no                    VARCHAR(32)   NOT NULL COMMENT '运输订单号(TO+yyyyMMdd+6位)',
  transport_mode        TINYINT       NOT NULL DEFAULT 1 COMMENT '业务模式：1整车FTL 2零担LTL 3大宗分批',
  source_type           TINYINT       NOT NULL DEFAULT 1 COMMENT '来源：1手工 2导入 3货主端',
  source_no             VARCHAR(64)   DEFAULT NULL COMMENT '外部/客户委托单号(软关联0耦合)',
  customer_id           BIGINT        NOT NULL COMMENT '货主客户编号(tms_customer.id)',
  customer_name         VARCHAR(128)  NOT NULL COMMENT '货主名称快照',
  goods_type            TINYINT       DEFAULT NULL COMMENT '货物类型(与tms_price_agreement_item字典同源)',
  require_pickup_time   DATETIME      DEFAULT NULL COMMENT '要求提货时间',
  require_delivery_time DATETIME      DEFAULT NULL COMMENT '要求送达时间',
  require_vehicle_type  TINYINT       DEFAULT NULL COMMENT '要求车型(与tms_vehicle/价格协议字典同源)',
  customer_remark       VARCHAR(512)  DEFAULT NULL COMMENT '货主可见备注(与内部remark物理隔离)',
  remark                VARCHAR(512)  DEFAULT NULL COMMENT '内部备注(门户VO永不返回)',
  sender_name           VARCHAR(128)  NOT NULL COMMENT '发货单位/人快照',
  sender_contact        VARCHAR(64)   DEFAULT NULL COMMENT '发货联系人',
  sender_mobile         VARCHAR(32)   NOT NULL COMMENT '发货联系电话',
  sender_area_id        INT           DEFAULT NULL COMMENT '发货省市区编号',
  sender_address        VARCHAR(256)  NOT NULL COMMENT '发货详细地址',
  receiver_name         VARCHAR(128)  NOT NULL COMMENT '收货单位/人快照',
  receiver_contact      VARCHAR(64)   DEFAULT NULL COMMENT '收货联系人',
  receiver_mobile       VARCHAR(32)   NOT NULL COMMENT '收货联系电话',
  receiver_area_id      INT           DEFAULT NULL COMMENT '收货省市区编号',
  receiver_address      VARCHAR(256)  NOT NULL COMMENT '收货详细地址',
  measure_type          TINYINT       NOT NULL DEFAULT 1 COMMENT '主计量维度：1重量(吨) 2体积(方) 3件数',
  planned_count         INT           NOT NULL DEFAULT 0 COMMENT '原计划总件数快照',
  planned_weight        DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '原计划总重量快照(吨)',
  planned_volume        DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '原计划总体积快照(方)',
  planned_measure       DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '当前有效计划主计量(防超派上限;大宗结清余量时调平)',
  dispatched_measure    DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '已派主计量(单维防超派原子锁列)',
  price_agreement_id    BIGINT        DEFAULT NULL COMMENT '命中应收价格协议编号快照',
  receivable_amount     BIGINT        NOT NULL DEFAULT 0 COMMENT '计划应收估价(分,仅报价快照;财务对账以tms_fee为唯一真相源)',
  settlement_method     TINYINT       NOT NULL DEFAULT 3 COMMENT '结算方式：1现结 2到付 3月结 4回单付',
  settlement_status     TINYINT       NOT NULL DEFAULT 0 COMMENT '应收结算状态：0未结算 10部分结算 20已结清(由TmsStatementSettleService回写)',
  status                TINYINT       NOT NULL DEFAULT 10 COMMENT '执行状态：5待受理(仅货主自建) 10待调度 20部分调度 30已调度 40运输中 50已签收 60已取消',
  accept_time           DATETIME      DEFAULT NULL COMMENT '受理时间，货主待受理时为空',
  cancel_reason         VARCHAR(256)  DEFAULT NULL COMMENT '取消或结清余量原因',
  creator               VARCHAR(64)   DEFAULT '' COMMENT '创建者',
  create_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater               VARCHAR(64)   DEFAULT '' COMMENT '更新者',
  update_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted               BIT           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id             BIGINT        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 运输订单主表';

CREATE UNIQUE INDEX uk_tms_order_no ON tms_order (tenant_id, no);
CREATE INDEX idx_tms_order_customer_status ON tms_order (tenant_id, customer_id, status);
CREATE INDEX idx_tms_order_source_no ON tms_order (tenant_id, customer_id, source_no);
CREATE INDEX idx_tms_order_create_time ON tms_order (tenant_id, create_time);

CREATE TABLE tms_order_item (
  id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '明细主键',
  order_id       BIGINT        NOT NULL COMMENT '运输订单编号',
  goods_code     VARCHAR(64)   DEFAULT NULL COMMENT '外部物料编码(软关联)',
  goods_name     VARCHAR(128)  NOT NULL COMMENT '货物名称',
  goods_standard VARCHAR(128)  DEFAULT NULL COMMENT '规格型号',
  package_type   VARCHAR(32)   DEFAULT NULL COMMENT '包装方式',
  count          INT           NOT NULL DEFAULT 0 COMMENT '件数',
  weight         DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '重量(吨)',
  volume         DECIMAL(12,3) NOT NULL DEFAULT 0.000 COMMENT '体积(方)',
  amount         BIGINT        DEFAULT NULL COMMENT '行金额(分)',
  remark         VARCHAR(256)  DEFAULT NULL COMMENT '货物备注',
  creator        VARCHAR(64)   DEFAULT '' COMMENT '创建者',
  create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater        VARCHAR(64)   DEFAULT '' COMMENT '更新者',
  update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted        BIT           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id      BIGINT        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 运输订单货物明细表';

CREATE INDEX idx_tms_order_item_order ON tms_order_item (order_id);

CREATE TABLE tms_price_agreement (
    id                   bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    no                   varchar(64)  NOT NULL COMMENT '协议编号',
    name                 varchar(128) NOT NULL COMMENT '协议名称',
    direction            tinyint      NOT NULL COMMENT '协议方向：1 应收，2 应付',
    partner_id           bigint       NOT NULL COMMENT '往来对象编号：应收为客户，应付为承运商',
    effective_start_date date         NOT NULL COMMENT '生效开始日期',
    effective_end_date   date         NOT NULL COMMENT '生效结束日期',
    status               tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0 启用，1 停用',
    loss_tolerance       decimal(7,3) DEFAULT NULL COMMENT '默认大宗允耗率(‰)，回单核收默认带出',
    remark               varchar(500) DEFAULT NULL COMMENT '备注',
    creator              varchar(64)  DEFAULT '' COMMENT '创建者',
    create_time          datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater              varchar(64)  DEFAULT '' COMMENT '更新者',
    update_time          datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted              bit          NOT NULL DEFAULT FALSE COMMENT '是否删除',
    tenant_id            bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id)
) COMMENT = 'TMS 价格协议表';
CREATE UNIQUE INDEX uk_tms_price_agreement_no ON tms_price_agreement (tenant_id, no);
CREATE INDEX idx_tms_price_agreement_partner ON tms_price_agreement (tenant_id, direction, partner_id, status);

CREATE TABLE tms_price_agreement_item (
    id            bigint         NOT NULL AUTO_INCREMENT COMMENT '编号',
    agreement_id  bigint         NOT NULL COMMENT '价格协议编号',
    sort          int            NOT NULL DEFAULT 0 COMMENT '排序',
    start_area_id int            DEFAULT NULL COMMENT '始发地区编号，空表示不限',
    end_area_id   int            DEFAULT NULL COMMENT '目的地区编号，空表示不限',
    goods_type    tinyint        DEFAULT NULL COMMENT '货物类型，空表示不限',
    vehicle_type  tinyint        DEFAULT NULL COMMENT '车型，空表示不限',
    price_type    tinyint        NOT NULL COMMENT '计价方式：1 一口价，2 按重，3 按泡，4 按件',
    measure_min   decimal(12, 3) NOT NULL DEFAULT 0 COMMENT '阶梯下限(吨/方/件)，包含',
    measure_max   decimal(12, 3) DEFAULT NULL COMMENT '阶梯上限(吨/方/件)，不包含，空表示无上限',
    unit_price    bigint         NOT NULL COMMENT '单价，单位：分(分/吨、分/方、分/件或一口价)',
    min_price     bigint         NOT NULL DEFAULT 0 COMMENT '最低收费，单位：分',
    creator       varchar(64)    DEFAULT '' COMMENT '创建者',
    create_time   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater       varchar(64)    DEFAULT '' COMMENT '更新者',
    update_time   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       bit            NOT NULL DEFAULT FALSE COMMENT '是否删除',
    tenant_id     bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id)
) COMMENT = 'TMS 价格协议明细表';
CREATE INDEX idx_tms_price_agreement_item_agreement ON tms_price_agreement_item (agreement_id);

CREATE TABLE tms_trip (
    id               bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    no               varchar(64)  NOT NULL COMMENT '派车单号',
    status           tinyint      NOT NULL DEFAULT 10 COMMENT '状态：10 待发车，20 运输中，30 已完成，40 已作废',
    carrier_id       bigint       DEFAULT NULL COMMENT '承运商编号，空表示自营',
    price_agreement_id bigint     DEFAULT NULL COMMENT '命中应付价格协议编号快照(防改版漂移)',
    vehicle_id       bigint       NOT NULL COMMENT '主车编号',
    vehicle_no       varchar(20)  NOT NULL COMMENT '主车车牌快照',
    trailer_id       bigint       DEFAULT NULL COMMENT '挂车编号',
    trailer_no       varchar(20)  DEFAULT NULL COMMENT '挂车车牌快照',
    driver_id        bigint       NOT NULL COMMENT '司机编号',
    driver_name      varchar(64)  NOT NULL COMMENT '司机姓名快照',
    driver_mobile    varchar(20)  DEFAULT NULL COMMENT '司机电话快照',
    plan_depart_time datetime     NOT NULL COMMENT '计划发车时间',
    depart_time      datetime     DEFAULT NULL COMMENT '实际发车时间',
    finish_time      datetime     DEFAULT NULL COMMENT '完成时间',
    cost_allocate_rule  tinyint      NOT NULL DEFAULT 1 COMMENT '成本分摊规则：1 重量，2 体积，3 件数，4 均摊',
    shared_cost      bigint       NOT NULL DEFAULT 0 COMMENT '共享应付总额，单位：分',
    cancel_time      datetime     DEFAULT NULL COMMENT '作废时间',
    cancel_reason    varchar(255) DEFAULT NULL COMMENT '作废原因',
    remark           varchar(500) DEFAULT NULL COMMENT '备注',
    creator          varchar(64)  DEFAULT '' COMMENT '创建者',
    create_time      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater          varchar(64)  DEFAULT '' COMMENT '更新者',
    update_time      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted          bit          NOT NULL DEFAULT FALSE COMMENT '是否删除',
    tenant_id        bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id)
) COMMENT = 'TMS 派车单表';
CREATE UNIQUE INDEX uk_tms_trip_no ON tms_trip (tenant_id, no);
CREATE INDEX idx_tms_trip_status_time ON tms_trip (tenant_id, status, plan_depart_time);
CREATE INDEX idx_tms_trip_vehicle ON tms_trip (vehicle_id, status);
CREATE INDEX idx_tms_trip_trailer ON tms_trip (trailer_id, status);
CREATE INDEX idx_tms_trip_driver ON tms_trip (driver_id, status);

CREATE TABLE tms_trip_stop (
    id               bigint         NOT NULL AUTO_INCREMENT COMMENT '编号',
    trip_id          bigint         NOT NULL COMMENT '派车单编号',
    sort             int            NOT NULL COMMENT '站点顺序',
    type             tinyint        NOT NULL COMMENT '站点类型：1 装货，2 卸货',
    status           tinyint        NOT NULL DEFAULT 10 COMMENT '状态：10 待到达，20 已到达，30 已完成',
    area_id          int            NOT NULL COMMENT '地区编号',
    address          varchar(255)   NOT NULL COMMENT '详细地址',
    contact_name     varchar(64)    DEFAULT NULL COMMENT '联系人',
    contact_mobile   varchar(20)    DEFAULT NULL COMMENT '联系电话',
    plan_arrive_time datetime       DEFAULT NULL COMMENT '计划到达时间',
    arrive_time      datetime       DEFAULT NULL COMMENT '实际到达时间',
    finish_time      datetime       DEFAULT NULL COMMENT '装卸完成时间',
    voucher_urls     varchar(2048)  DEFAULT NULL COMMENT '装卸凭证地址，逗号分隔',
    remark           varchar(500)   DEFAULT NULL COMMENT '备注',
    creator          varchar(64)    DEFAULT '' COMMENT '创建者',
    create_time      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater          varchar(64)    DEFAULT '' COMMENT '更新者',
    update_time      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted          bit            NOT NULL DEFAULT FALSE COMMENT '是否删除',
    tenant_id        bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id)
) COMMENT = 'TMS 派车单经停站表';
CREATE INDEX idx_tms_trip_stop_trip ON tms_trip_stop (trip_id, sort);

CREATE TABLE tms_trip_order (
    id               bigint         NOT NULL AUTO_INCREMENT COMMENT '编号',
    trip_id          bigint         NOT NULL COMMENT '派车单编号',
    order_id         bigint         NOT NULL COMMENT '订单编号',
    load_stop_id     bigint         NOT NULL COMMENT '装货站编号',
    unload_stop_id   bigint         NOT NULL COMMENT '卸货站编号',
    loaded_measure   decimal(12, 3) NOT NULL COMMENT '本车实装主计量',
    loaded_weight    decimal(12, 3) DEFAULT NULL COMMENT '实装重量，单位：吨',
    loaded_volume    decimal(12, 3) DEFAULT NULL COMMENT '实装体积，单位：m³',
    loaded_count  int            DEFAULT NULL COMMENT '实装件数',
    unloaded_measure decimal(12, 3) DEFAULT NULL COMMENT '实卸主计量(吨/方/件，由TmsTransitExecutionService同步自tms_receipt)',
    allocated_cost   bigint         NOT NULL DEFAULT 0 COMMENT '分摊成本，单位：分',
    remark           varchar(500)   DEFAULT NULL COMMENT '备注',
    creator          varchar(64)    DEFAULT '' COMMENT '创建者',
    create_time      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater          varchar(64)    DEFAULT '' COMMENT '更新者',
    update_time      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted          bit            NOT NULL DEFAULT FALSE COMMENT '是否删除',
    tenant_id        bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (id)
) COMMENT = 'TMS 派车单订单关联表';
CREATE INDEX idx_tms_trip_order_trip ON tms_trip_order (trip_id);
CREATE INDEX idx_tms_trip_order_order ON tms_trip_order (order_id);

CREATE TABLE tms_track_event (
  id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '编号',
  trip_id         BIGINT        NOT NULL COMMENT '车次编号',
  order_id        BIGINT        DEFAULT NULL COMMENT '订单编号',
  event_type      TINYINT       NOT NULL COMMENT '节点类型：10装货 20发车 30途经 40到达 50卸货 60签收',
  event_time      DATETIME      NOT NULL COMMENT '实际发生时间',
  operator_source TINYINT       NOT NULL COMMENT '操作来源：10司机打卡 20调度代操作',
  longitude       DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
  latitude        DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
  address         VARCHAR(255)  DEFAULT NULL COMMENT '位置描述',
  file_urls       VARCHAR(2000) DEFAULT NULL COMMENT '现场照片',
  remark          VARCHAR(500)  DEFAULT NULL COMMENT '备注',
  creator         VARCHAR(64)   DEFAULT '' COMMENT '创建者',
  create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater         VARCHAR(64)   DEFAULT '' COMMENT '更新者',
  update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted         BIT           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id       BIGINT        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 在途节点表';

CREATE INDEX idx_tms_track_event_trip ON tms_track_event (trip_id, event_time);
CREATE INDEX idx_tms_track_event_order ON tms_track_event (order_id);

CREATE TABLE tms_receipt (
  id                    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '编号',
  order_id              BIGINT        NOT NULL COMMENT '订单编号',
  trip_id               BIGINT        NOT NULL COMMENT '车次编号',
  status                TINYINT       NOT NULL DEFAULT 0 COMMENT '回单状态：0待上传 10待核收 20已核收 30已驳回 40豁免放行(无回单/全损)',
  sign_time             DATETIME      NOT NULL COMMENT '签收时间',
  signer_name           VARCHAR(64)   DEFAULT NULL COMMENT '签收人',
  file_urls             VARCHAR(2000) DEFAULT NULL COMMENT '回单照片',
  pound_file_urls       VARCHAR(2000) DEFAULT NULL COMMENT '磅单照片',
  load_weight           DECIMAL(12,3) DEFAULT NULL COMMENT '装货净重，单位：吨',
  receive_weight        DECIMAL(12,3) DEFAULT NULL COMMENT '实收净重，单位：吨',
  loss_tolerance        DECIMAL(7,3)  DEFAULT NULL COMMENT '允许损耗率，单位：千分之一',
  audit_user_id         BIGINT        DEFAULT NULL COMMENT '审核人',
  audit_time            DATETIME      DEFAULT NULL COMMENT '审核时间',
  audit_remark          VARCHAR(500)  DEFAULT NULL COMMENT '审核意见',
  remark                VARCHAR(500)  DEFAULT NULL COMMENT '备注',
  creator               VARCHAR(64)   DEFAULT '' COMMENT '创建者',
  create_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater               VARCHAR(64)   DEFAULT '' COMMENT '更新者',
  update_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted               BIT           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id             BIGINT        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 回单表';

CREATE UNIQUE INDEX uk_tms_receipt_order_trip ON tms_receipt (tenant_id, order_id, trip_id);
CREATE INDEX idx_tms_receipt_trip ON tms_receipt (trip_id);
CREATE INDEX idx_tms_receipt_status ON tms_receipt (tenant_id, status, sign_time);

CREATE TABLE tms_exception (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '编号',
  no            VARCHAR(32)   NOT NULL COMMENT '异常单号',
  order_id      BIGINT        DEFAULT NULL COMMENT '订单编号',
  trip_id       BIGINT        DEFAULT NULL COMMENT '车次编号',
  type          TINYINT       NOT NULL COMMENT '异常类型：10压车 20货损 30短少 40晚点 50全损',
  occur_time    DATETIME      NOT NULL COMMENT '发生时间',
  description   VARCHAR(1000) NOT NULL COMMENT '异常描述',
  file_urls     VARCHAR(2000) DEFAULT NULL COMMENT '现场照片',
  report_source TINYINT       NOT NULL COMMENT '上报来源：10司机 20调度 30回单核收',
  status        TINYINT       NOT NULL DEFAULT 0 COMMENT '状态：0待处理 10已定责 20已关闭',
  liable_type   TINYINT       DEFAULT NULL COMMENT '责任方类型：10货主 20承运商 30司机 40我方或不可抗力',
  liable_id     BIGINT        DEFAULT NULL COMMENT '责任方编号',
  audit_user_id BIGINT        DEFAULT NULL COMMENT '审核人',
  audit_time    DATETIME      DEFAULT NULL COMMENT '审核时间',
  audit_remark  VARCHAR(500)  DEFAULT NULL COMMENT '审核意见',
  creator       VARCHAR(64)   DEFAULT '' COMMENT '创建者',
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater       VARCHAR(64)   DEFAULT '' COMMENT '更新者',
  update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted       BIT           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id     BIGINT        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 异常理赔表';

CREATE UNIQUE INDEX uk_tms_exception_no ON tms_exception (tenant_id, no);
CREATE INDEX idx_tms_exception_order ON tms_exception (order_id);
CREATE INDEX idx_tms_exception_trip ON tms_exception (trip_id);
CREATE INDEX idx_tms_exception_status ON tms_exception (tenant_id, status, create_time);

CREATE TABLE tms_fee (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '编号',
  direction     TINYINT      NOT NULL COMMENT '方向：1 应收 2 应付',
  order_id      BIGINT       DEFAULT NULL COMMENT '订单编号，车次共享应付为空',
  trip_id       BIGINT       DEFAULT NULL COMMENT '车次编号(共享应付必填且order_id为空;大宗按车应收与order_id同填)',
  party_type    TINYINT      DEFAULT NULL COMMENT '往来方类型：1 货主 2 承运商 3 司机',
  party_id      BIGINT       DEFAULT NULL COMMENT '往来方编号',
  party_name    VARCHAR(64)  DEFAULT NULL COMMENT '往来方名称快照',
  fee_type      TINYINT      NOT NULL COMMENT '费用类型：10运费 20预付款 30放空费 40压车费 50取消费 60异常理赔 90其他',
  source_type   TINYINT      NOT NULL COMMENT '来源：1订单计价 2车次派车 3人工增补扣款 4异常定责 5大宗回单核收',
  source_id     BIGINT       DEFAULT NULL COMMENT '来源单编号',
  amount        BIGINT       NOT NULL COMMENT '金额，单位分，负数为扣款',
  need_receipt_status     BIT    NOT NULL DEFAULT TRUE COMMENT '是否受电子回单核收闸门限制(预付/现结/到付/放空/取消/异常=FALSE)',
  price_agreement_item_id BIGINT DEFAULT NULL COMMENT '命中协议明细ID快照(防改版漂移)',
  unit_price              BIGINT DEFAULT NULL COMMENT '生成时快照单价(分)',
  occur_time    DATETIME     NOT NULL COMMENT '发生时间',
  statement_id  BIGINT       DEFAULT NULL COMMENT '对账单编号，空为未入账',
  voucher_urls  VARCHAR(2000) DEFAULT NULL COMMENT '凭证地址，逗号分隔',
  remark        VARCHAR(512) DEFAULT NULL COMMENT '备注',
  creator       VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater       VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted       BIT          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 费用流水';

CREATE INDEX idx_tms_fee_order     ON tms_fee (order_id, direction);
CREATE INDEX idx_tms_fee_trip      ON tms_fee (trip_id, order_id, direction);
CREATE INDEX idx_tms_fee_party     ON tms_fee (party_type, party_id, direction, statement_id);
CREATE INDEX idx_tms_fee_statement ON tms_fee (statement_id);

CREATE TABLE tms_statement (
  id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '编号',
  no      VARCHAR(32)  NOT NULL COMMENT '对账单号',
  direction         TINYINT      NOT NULL COMMENT '方向：1 应收 2 应付',
  party_type        TINYINT      NOT NULL COMMENT '往来方类型：1 货主 2 承运商 3 司机',
  party_id          BIGINT       NOT NULL COMMENT '往来方编号',
  party_name        VARCHAR(64)  NOT NULL COMMENT '往来方名称快照',
  period_start      DATE         NOT NULL COMMENT '账期开始',
  period_end        DATE         NOT NULL COMMENT '账期截止',
  due_date          DATE         DEFAULT NULL COMMENT '到期日',
  fee_amount        BIGINT       NOT NULL DEFAULT 0 COMMENT '费用合计，单位分',
  net_amount        BIGINT       NOT NULL DEFAULT 0 COMMENT '净额，单位分',
  paid_amount       BIGINT       NOT NULL DEFAULT 0 COMMENT '已核销金额，单位分',
  status            TINYINT      NOT NULL DEFAULT 10 COMMENT '账单状态：10草稿 20已确认(支持月结汇总或现结一单一结)',
  settlement_status TINYINT      NOT NULL DEFAULT 0 COMMENT '结算状态：0 未核销 10 部分核销 20 已结清',
  confirm_user_id   BIGINT       DEFAULT NULL COMMENT '确认人',
  confirm_time            DATETIME     DEFAULT NULL COMMENT '内部确认时间',
  customer_confirm_time   DATETIME     DEFAULT NULL COMMENT '货主确认时间',
  customer_confirm_status TINYINT      NOT NULL DEFAULT 0 COMMENT '货主确认状态：0未推送 10待确认 20已确认 30有异议',
  dispute_reason          VARCHAR(500) DEFAULT NULL COMMENT '货主异议说明',
  dispute_time            DATETIME     DEFAULT NULL COMMENT '货主提异议时间',
  remark            VARCHAR(512) DEFAULT NULL COMMENT '备注',
  creator           VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater           VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  update_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted           BIT          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id         BIGINT       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 对账单';

CREATE UNIQUE INDEX uk_tms_statement_no ON tms_statement (tenant_id, no);
CREATE INDEX idx_tms_statement_party  ON tms_statement (party_type, party_id, direction, status);
CREATE INDEX idx_tms_statement_settle ON tms_statement (direction, settlement_status);

CREATE TABLE tms_statement_item (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '编号',
  statement_id  BIGINT       NOT NULL COMMENT '对账单编号',
  item_type     TINYINT      NOT NULL COMMENT '行类型：1 费用 2 调差',
  fee_id        BIGINT       DEFAULT NULL COMMENT '费用编号，调差行为空',
  amount        BIGINT       NOT NULL COMMENT '金额，单位分，可为负',
  adjust_reason TINYINT      DEFAULT NULL COMMENT '调差原因',
  remark        VARCHAR(512) DEFAULT NULL COMMENT '说明',
  creator       VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater       VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted       BIT          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 对账单明细';

CREATE INDEX idx_tms_statement_item_statement ON tms_statement_item (statement_id);
CREATE INDEX idx_tms_statement_item_fee       ON tms_statement_item (fee_id);

CREATE TABLE tms_payment (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '编号',
  no     VARCHAR(32)  NOT NULL COMMENT '收付款单号',
  direction      TINYINT      NOT NULL COMMENT '方向：1 收款 2 付款',
  party_type     TINYINT      NOT NULL COMMENT '往来方类型：1 货主 2 承运商 3 司机',
  party_id       BIGINT       NOT NULL COMMENT '往来方编号',
  party_name     VARCHAR(64)  NOT NULL COMMENT '往来方名称快照',
  amount         BIGINT       NOT NULL COMMENT '金额，单位分',
  payment_method TINYINT      NOT NULL COMMENT '收付方式',
  bank_flow_no   VARCHAR(64)  DEFAULT NULL COMMENT '银行流水号，重复仅提示',
  payment_time   DATETIME     NOT NULL COMMENT '收付时间',
  voucher_urls   VARCHAR(2000) DEFAULT NULL COMMENT '水单凭证地址，逗号分隔',
  status         TINYINT      NOT NULL DEFAULT 10 COMMENT '状态：10 已核销 20 已作废',
  void_user_id   BIGINT       DEFAULT NULL COMMENT '作废人',
  void_time      DATETIME     DEFAULT NULL COMMENT '作废时间',
  void_reason    VARCHAR(255) DEFAULT NULL COMMENT '作废原因',
  remark         VARCHAR(512) DEFAULT NULL COMMENT '备注',
  creator        VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater        VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted        BIT          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id      BIGINT       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 收付款单';

CREATE UNIQUE INDEX uk_tms_payment_no ON tms_payment (tenant_id, no);
CREATE INDEX idx_tms_payment_party     ON tms_payment (party_type, party_id, direction);
CREATE INDEX idx_tms_payment_bank_flow ON tms_payment (bank_flow_no);
CREATE INDEX idx_tms_payment_time      ON tms_payment (payment_time);

CREATE TABLE tms_payment_item (
  id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '编号',
  payment_id   BIGINT      NOT NULL COMMENT '收付款单编号',
  statement_id BIGINT      NOT NULL COMMENT '对账单编号',
  amount       BIGINT      NOT NULL COMMENT '核销金额，单位分',
  creator      VARCHAR(64) DEFAULT '' COMMENT '创建者',
  create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater      VARCHAR(64) DEFAULT '' COMMENT '更新者',
  update_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted      BIT         NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id    BIGINT      NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 收付款核销明细';

CREATE UNIQUE INDEX uk_tms_payment_item ON tms_payment_item (payment_id, statement_id);
CREATE INDEX idx_tms_payment_item_statement ON tms_payment_item (statement_id);

CREATE TABLE tms_customer (
  id                  bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  code                varchar(32)    NOT NULL COMMENT '货主编码',
  name                varchar(128)   NOT NULL COMMENT '货主名称',
  short_name          varchar(64)    DEFAULT NULL COMMENT '简称',
  tax_no              varchar(32)    DEFAULT NULL COMMENT '税号',
  contact_name        varchar(64)    DEFAULT NULL COMMENT '主联系人',
  contact_mobile      varchar(20)    DEFAULT NULL COMMENT '联系手机',
  settlement_method         tinyint        NOT NULL COMMENT '默认结算方式：1现结 2到付 3月结 4回单付',
  account_period_days int            NOT NULL DEFAULT 0 COMMENT '账期天数',
  credit_limit        bigint         DEFAULT NULL COMMENT '授信额度(分)，空为不控制；一期超额仅预警不硬拦',
  principal_user_id   bigint         DEFAULT NULL COMMENT '负责业务员',
  status              tinyint        NOT NULL DEFAULT 0 COMMENT '状态：0启用 1停用',
  remark              varchar(500)   DEFAULT NULL COMMENT '备注',
  creator             varchar(64)    DEFAULT '' COMMENT '创建者',
  create_time         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater             varchar(64)    DEFAULT '' COMMENT '更新者',
  update_time         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted             bit            NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id           bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 货主';
CREATE INDEX idx_tms_customer_code ON tms_customer (code);
CREATE INDEX idx_tms_customer_name ON tms_customer (name);

CREATE TABLE tms_customer_address (
  id             bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  customer_id    bigint        NOT NULL COMMENT '货主编号',
  address_type   tinyint       NOT NULL COMMENT '类型：1装货 2卸货 3通用',
  site_name      varchar(128)  DEFAULT NULL COMMENT '装卸点名称',
  contact_name   varchar(64)   NOT NULL COMMENT '联系人',
  contact_mobile varchar(20)   NOT NULL COMMENT '联系手机',
  area_id        int           NOT NULL COMMENT '区县编号',
  address        varchar(255)  NOT NULL COMMENT '详细地址',
  longitude      decimal(10,6) DEFAULT NULL COMMENT '经度 GCJ-02',
  latitude       decimal(10,6) DEFAULT NULL COMMENT '纬度 GCJ-02',
  default_status bit           NOT NULL DEFAULT FALSE COMMENT '是否默认',
  remark         varchar(500)  DEFAULT NULL COMMENT '备注',
  creator        varchar(64)   DEFAULT '' COMMENT '创建者',
  create_time    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater        varchar(64)   DEFAULT '' COMMENT '更新者',
  update_time    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted        bit           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id      bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 货主常用地址';
CREATE INDEX idx_tms_customer_address_customer ON tms_customer_address (customer_id, address_type);

CREATE TABLE tms_party_user (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  party_type  tinyint      NOT NULL COMMENT '协同方：1货主 2承运商(保留) 3司机',
  party_id    bigint       NOT NULL COMMENT '协同方编号',
  user_id     bigint       NOT NULL COMMENT '系统用户编号',
  status      tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0启用 1停用',
  remark      varchar(500) DEFAULT NULL COMMENT '备注',
  creator     varchar(64)  DEFAULT '' COMMENT '创建者',
  create_time datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater     varchar(64)  DEFAULT '' COMMENT '更新者',
  update_time datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted     bit          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 协同账号绑定';
CREATE INDEX idx_tms_party_user_party ON tms_party_user (party_type, party_id);
CREATE INDEX idx_tms_party_user_user ON tms_party_user (user_id);
CREATE UNIQUE INDEX uk_tms_party_user_bind ON tms_party_user (tenant_id, user_id, party_type, party_id);

CREATE TABLE tms_carrier (
  id                  bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  code                varchar(32)  NOT NULL COMMENT '承运商编码',
  name                varchar(128) NOT NULL COMMENT '承运商名称',
  carrier_type        tinyint      NOT NULL COMMENT '类型：1企业承运商 2外协车队/个体',
  tax_no              varchar(32)  DEFAULT NULL COMMENT '统一社会信用代码',
  contact_name        varchar(64)  NOT NULL COMMENT '联系人',
  contact_mobile      varchar(20)  NOT NULL COMMENT '联系手机',
  settlement_method         tinyint      NOT NULL COMMENT '默认结算方式：1现结 2到付 3月结 4回单付',
  account_period_days int          NOT NULL DEFAULT 0 COMMENT '账期天数',
  bank_account_name   varchar(128) DEFAULT NULL COMMENT '收款户名',
  bank_name           varchar(128) DEFAULT NULL COMMENT '开户行及支行',
  bank_account        varchar(64)  DEFAULT NULL COMMENT '收款账号',
  status              tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0启用 1停用',
  remark              varchar(500) DEFAULT NULL COMMENT '备注',
  creator             varchar(64)  DEFAULT '' COMMENT '创建者',
  create_time         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater             varchar(64)  DEFAULT '' COMMENT '更新者',
  update_time         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted             bit          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id           bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 承运商';
CREATE INDEX idx_tms_carrier_code ON tms_carrier (code);
CREATE INDEX idx_tms_carrier_name ON tms_carrier (name);

CREATE TABLE tms_cert (
  id          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  owner_type  tinyint       NOT NULL COMMENT '归属：1承运商 2车辆 3司机',
  owner_id    bigint        NOT NULL COMMENT '归属对象编号',
  certificate_type   tinyint       NOT NULL COMMENT '类型：11经营许可 21行驶证 22营运证 23交强险 24商业险 31驾驶证 32从业资格证',
  certificate_no     varchar(64)   DEFAULT NULL COMMENT '证号或保单号',
  issuer      varchar(128)  DEFAULT NULL COMMENT '发证机关或保险公司',
  start_date  date          DEFAULT NULL COMMENT '生效日期',
  expire_date date          DEFAULT NULL COMMENT '到期日期，含当日；空表示长期有效',
  file_urls   varchar(2048) DEFAULT NULL COMMENT '附件地址，逗号分隔',
  remark      varchar(500)  DEFAULT NULL COMMENT '备注',
  creator     varchar(64)   DEFAULT '' COMMENT '创建者',
  create_time datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater     varchar(64)   DEFAULT '' COMMENT '更新者',
  update_time datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted     bit           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id   bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 运力证照';
CREATE INDEX idx_tms_cert_owner ON tms_cert (owner_type, owner_id, certificate_type);
CREATE INDEX idx_tms_cert_expire ON tms_cert (expire_date);

CREATE TABLE tms_vehicle (
  id                 bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  plate_no           varchar(16)   NOT NULL COMMENT '车牌号，去空格并转大写',
  plate_color        tinyint       NOT NULL COMMENT '颜色：1蓝 2黄 3绿 4黄绿 9其他',
  vehicle_category   tinyint       NOT NULL COMMENT '类别：1主车 2挂车',
  ownership_type     tinyint       NOT NULL COMMENT '归属：1自有 2外协',
  carrier_id         bigint        DEFAULT NULL COMMENT '承运商编号，外协必填',
  vehicle_type       tinyint       NOT NULL COMMENT '车型字典，1为牵引车',
  vehicle_length     decimal(6,2)  DEFAULT NULL COMMENT '车长(米)',
  load_weight        decimal(10,3) DEFAULT NULL COMMENT '核载吨位(吨)',
  load_volume        decimal(10,3) DEFAULT NULL COMMENT '核载方数(立方米)',
  gross_weight       decimal(10,3) DEFAULT NULL COMMENT '总质量(吨)',
  traction_weight    decimal(10,3) DEFAULT NULL COMMENT '准牵引总质量(吨)',
  default_trailer_id bigint        DEFAULT NULL COMMENT '默认挂车编号',
  vin                varchar(32)   DEFAULT NULL COMMENT '车辆识别代号',
  status             tinyint       NOT NULL DEFAULT 0 COMMENT '状态：0启用 1停用',
  remark             varchar(500)  DEFAULT NULL COMMENT '备注',
  creator            varchar(64)   DEFAULT '' COMMENT '创建者',
  create_time        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater            varchar(64)   DEFAULT '' COMMENT '更新者',
  update_time        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted            bit           NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id          bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 车辆';
CREATE INDEX idx_tms_vehicle_plate ON tms_vehicle (plate_no);
CREATE INDEX idx_tms_vehicle_carrier ON tms_vehicle (carrier_id);
CREATE INDEX idx_tms_vehicle_trailer ON tms_vehicle (default_trailer_id);

CREATE TABLE tms_driver (
  id                 bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  name               varchar(64)  NOT NULL COMMENT '姓名',
  mobile             varchar(20)  NOT NULL COMMENT '手机号',
  id_card_no         varchar(32)  DEFAULT NULL COMMENT '身份证号',
  ownership_type     tinyint      NOT NULL COMMENT '归属：1自有 2外协',
  carrier_id         bigint       DEFAULT NULL COMMENT '承运商编号，外协必填',
  license_type       varchar(16)  NOT NULL COMMENT '准驾车型',
  default_vehicle_id bigint       DEFAULT NULL COMMENT '默认主车编号',
  status             tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0启用 1停用',
  remark             varchar(500) DEFAULT NULL COMMENT '备注',
  creator            varchar(64)  DEFAULT '' COMMENT '创建者',
  create_time        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater            varchar(64)  DEFAULT '' COMMENT '更新者',
  update_time        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted            bit          NOT NULL DEFAULT FALSE COMMENT '是否删除',
  tenant_id          bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id)
) COMMENT = 'TMS 司机';
CREATE INDEX idx_tms_driver_mobile ON tms_driver (mobile);
CREATE INDEX idx_tms_driver_carrier ON tms_driver (carrier_id);
CREATE INDEX idx_tms_driver_vehicle ON tms_driver (default_vehicle_id);

-- ----------------------------
-- 字典
-- ----------------------------
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (700, 'TMS 结算方式', 'tms_settlement_method', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (701, 'TMS 货主地址类型', 'tms_customer_address_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (702, 'TMS 往来方类型', 'tms_party_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (704, 'TMS 承运商类型', 'tms_carrier_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (705, 'TMS 证照归属类型', 'tms_cert_owner_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (706, 'TMS 证照状态', 'tms_cert_state', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (707, 'TMS 车牌颜色', 'tms_plate_color', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (708, 'TMS 车辆类别', 'tms_vehicle_category', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (709, 'TMS 运力归属', 'tms_ownership_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (710, 'TMS 车型', 'tms_vehicle_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (711, 'TMS 运输订单状态', 'tms_order_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (712, 'TMS 业务模式', 'tms_transport_mode', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (713, 'TMS 运输订单来源', 'tms_order_source_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (714, 'TMS 主计量维度', 'tms_measure_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (715, 'TMS 结算状态', 'tms_settlement_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (716, 'TMS 费用方向', 'tms_fee_direction', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (717, 'TMS 计价方式', 'tms_price_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (718, 'TMS 派车单状态', 'tms_trip_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (719, 'TMS 经停站类型', 'tms_trip_stop_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (720, 'TMS 经停站状态', 'tms_trip_stop_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (721, 'TMS 成本分摊规则', 'tms_cost_allocate_rule', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (722, 'TMS 在途节点类型', 'tms_track_event_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (724, 'TMS 回单状态', 'tms_receipt_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (727, 'TMS 异常类型', 'tms_exception_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (728, 'TMS 异常状态', 'tms_exception_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (729, 'TMS 异常责任方类型', 'tms_exception_liable_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (730, 'TMS 异常上报来源', 'tms_exception_report_source', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (731, 'TMS 费用类型', 'tms_fee_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (732, 'TMS 费用来源', 'tms_fee_source_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (733, 'TMS 对账单状态', 'tms_statement_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (734, 'TMS 货主确认状态', 'tms_customer_confirm_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (735, 'TMS 对账调差原因', 'tms_statement_adjust_reason', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (736, 'TMS 收付方式', 'tms_payment_method', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (737, 'TMS 收付款单状态', 'tms_payment_status', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (739, 'TMS 证照类型', 'tms_cert_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (740, 'TMS 货物类型', 'tms_goods_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES (741, 'TMS 准驾车型', 'tms_license_type', 0, '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0', '1970-01-01 00:00:00');

INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3300, 1, '现结', '1', 'tms_settlement_method', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3301, 2, '到付', '2', 'tms_settlement_method', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3302, 3, '月结', '3', 'tms_settlement_method', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3303, 4, '回单付', '4', 'tms_settlement_method', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3304, 1, '装货', '1', 'tms_customer_address_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3305, 2, '卸货', '2', 'tms_customer_address_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3306, 3, '通用', '3', 'tms_customer_address_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3307, 1, '货主', '1', 'tms_party_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3308, 2, '承运商', '2', 'tms_party_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3309, 3, '司机', '3', 'tms_party_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3313, 1, '企业承运商', '1', 'tms_carrier_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3314, 2, '外协车队/个体', '2', 'tms_carrier_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3315, 1, '承运商', '1', 'tms_cert_owner_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3316, 2, '车辆', '2', 'tms_cert_owner_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3317, 3, '司机', '3', 'tms_cert_owner_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3318, 1, '正常', '0', 'tms_cert_state', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3319, 2, '临期', '10', 'tms_cert_state', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3320, 3, '已过期', '20', 'tms_cert_state', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3321, 4, '未录入', '30', 'tms_cert_state', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3322, 5, '未生效', '40', 'tms_cert_state', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3323, 1, '蓝牌', '1', 'tms_plate_color', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3324, 2, '黄牌', '2', 'tms_plate_color', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3325, 3, '绿牌', '3', 'tms_plate_color', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3326, 4, '黄绿牌', '4', 'tms_plate_color', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3327, 5, '其他', '9', 'tms_plate_color', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3328, 1, '主车', '1', 'tms_vehicle_category', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3329, 2, '挂车', '2', 'tms_vehicle_category', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3330, 1, '自有', '1', 'tms_ownership_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3331, 2, '外协', '2', 'tms_ownership_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3332, 1, '牵引车', '1', 'tms_vehicle_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3333, 2, '高栏车', '2', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3334, 3, '厢式车', '3', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3335, 4, '平板车', '4', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3336, 5, '冷藏车', '5', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3337, 6, '自卸车', '6', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3338, 7, '罐式车', '7', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3339, 8, '其他', '9', 'tms_vehicle_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3340, 1, '待受理', '5', 'tms_order_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3341, 2, '待调度', '10', 'tms_order_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3342, 3, '部分调度', '20', 'tms_order_status', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3343, 4, '已调度', '30', 'tms_order_status', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3344, 5, '运输中', '40', 'tms_order_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3345, 6, '已签收', '50', 'tms_order_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3346, 7, '已取消', '60', 'tms_order_status', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3347, 1, '整车', '1', 'tms_transport_mode', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3348, 2, '零担', '2', 'tms_transport_mode', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3349, 3, '大宗分批', '3', 'tms_transport_mode', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3350, 1, '手工', '1', 'tms_order_source_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3351, 2, '导入', '2', 'tms_order_source_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3352, 3, '货主端', '3', 'tms_order_source_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3354, 1, '重量', '1', 'tms_measure_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3355, 2, '体积', '2', 'tms_measure_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3356, 3, '件数', '3', 'tms_measure_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3357, 1, '未结算', '0', 'tms_settlement_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3358, 2, '部分结算', '10', 'tms_settlement_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3359, 3, '已结清', '20', 'tms_settlement_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3360, 1, '应收', '1', 'tms_fee_direction', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3361, 2, '应付', '2', 'tms_fee_direction', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3362, 1, '一口价', '1', 'tms_price_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3363, 2, '按重', '2', 'tms_price_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3364, 3, '按泡', '3', 'tms_price_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3365, 4, '按件', '4', 'tms_price_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3366, 1, '待发车', '10', 'tms_trip_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3367, 2, '运输中', '20', 'tms_trip_status', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3368, 3, '已完成', '30', 'tms_trip_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3369, 4, '已作废', '40', 'tms_trip_status', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3370, 1, '装货', '1', 'tms_trip_stop_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3371, 2, '卸货', '2', 'tms_trip_stop_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3372, 1, '待到达', '10', 'tms_trip_stop_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3373, 2, '已到达', '20', 'tms_trip_stop_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3374, 3, '已完成', '30', 'tms_trip_stop_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3375, 1, '按重量', '1', 'tms_cost_allocate_rule', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3376, 2, '按体积', '2', 'tms_cost_allocate_rule', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3377, 3, '按件数', '3', 'tms_cost_allocate_rule', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3378, 4, '均摊', '4', 'tms_cost_allocate_rule', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3379, 1, '装货', '10', 'tms_track_event_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3380, 2, '发车', '20', 'tms_track_event_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3381, 3, '途经', '30', 'tms_track_event_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3382, 4, '到达', '40', 'tms_track_event_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3383, 5, '卸货', '50', 'tms_track_event_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3384, 6, '签收', '60', 'tms_track_event_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3387, 1, '待上传', '0', 'tms_receipt_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3388, 2, '待核收', '10', 'tms_receipt_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3389, 3, '已核收', '20', 'tms_receipt_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3390, 4, '已驳回', '30', 'tms_receipt_status', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3391, 5, '豁免放行', '40', 'tms_receipt_status', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3398, 1, '压车', '10', 'tms_exception_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3399, 2, '货损', '20', 'tms_exception_type', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3400, 3, '短少', '30', 'tms_exception_type', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3401, 4, '晚点', '40', 'tms_exception_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3402, 5, '全损', '50', 'tms_exception_type', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3404, 1, '待处理', '0', 'tms_exception_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3405, 2, '已定责', '10', 'tms_exception_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3406, 3, '已关闭', '20', 'tms_exception_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3407, 1, '货主', '10', 'tms_exception_liable_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3408, 2, '承运商', '20', 'tms_exception_liable_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3409, 3, '司机', '30', 'tms_exception_liable_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3410, 4, '我方/不可抗力', '40', 'tms_exception_liable_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3411, 1, '司机', '10', 'tms_exception_report_source', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3412, 2, '调度', '20', 'tms_exception_report_source', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3413, 3, '回单核收', '30', 'tms_exception_report_source', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3414, 1, '运费', '10', 'tms_fee_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3415, 2, '预付款', '20', 'tms_fee_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3416, 3, '放空费', '30', 'tms_fee_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3417, 4, '压车费', '40', 'tms_fee_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3418, 5, '取消费', '50', 'tms_fee_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3419, 6, '异常理赔', '60', 'tms_fee_type', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3420, 7, '其他', '90', 'tms_fee_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3421, 1, '订单计价', '1', 'tms_fee_source_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3422, 2, '派车应付', '2', 'tms_fee_source_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3423, 3, '人工增补扣款', '3', 'tms_fee_source_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3424, 4, '异常定责', '4', 'tms_fee_source_type', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3425, 5, '大宗回单核收', '5', 'tms_fee_source_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3426, 1, '草稿', '10', 'tms_statement_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3427, 2, '已确认', '20', 'tms_statement_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3428, 1, '未推送', '0', 'tms_customer_confirm_status', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3429, 2, '待确认', '10', 'tms_customer_confirm_status', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3430, 3, '已确认', '20', 'tms_customer_confirm_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3431, 4, '有异议', '30', 'tms_customer_confirm_status', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3433, 1, '抹零', '1', 'tms_statement_adjust_reason', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3434, 2, '尾差', '2', 'tms_statement_adjust_reason', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3435, 3, '协商让利', '3', 'tms_statement_adjust_reason', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3436, 4, '其他', '9', 'tms_statement_adjust_reason', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3437, 1, '银行转账', '1', 'tms_payment_method', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3438, 2, '现金', '2', 'tms_payment_method', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3439, 3, '微信', '3', 'tms_payment_method', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3440, 4, '支付宝', '4', 'tms_payment_method', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3441, 5, '承兑汇票', '5', 'tms_payment_method', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3442, 6, '其他', '9', 'tms_payment_method', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3443, 1, '已核销', '10', 'tms_payment_status', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3444, 2, '已作废', '20', 'tms_payment_status', 0, 'danger', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3451, 1, '道路运输经营许可证', '11', 'tms_cert_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3452, 2, '行驶证', '21', 'tms_cert_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3453, 3, '道路运输证', '22', 'tms_cert_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3454, 4, '交强险', '23', 'tms_cert_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3455, 5, '商业险', '24', 'tms_cert_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3456, 6, '驾驶证', '31', 'tms_cert_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3457, 7, '从业资格证', '32', 'tms_cert_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3458, 1, '普通货物', '1', 'tms_goods_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3459, 2, '钢材建材', '2', 'tms_goods_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3460, 3, '快消食品', '3', 'tms_goods_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3461, 4, '日化用品', '4', 'tms_goods_type', 0, 'success', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3462, 5, '机械设备', '5', 'tms_goods_type', 0, 'warning', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3463, 6, '冷链货物', '6', 'tms_goods_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3464, 7, '煤炭矿石', '7', 'tms_goods_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3465, 8, '其他', '9', 'tms_goods_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3466, 1, 'A1', 'A1', 'tms_license_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3467, 2, 'A2', 'A2', 'tms_license_type', 0, 'primary', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3468, 3, 'B1', 'B1', 'tms_license_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3469, 4, 'B2', 'B2', 'tms_license_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (3470, 5, 'C1', 'C1', 'tms_license_type', 0, 'info', '', '', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');

-- ----------------------------
-- 菜单与按钮权限
-- ----------------------------
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25700, 'TMS 系统', '', 1, 320, 0, '/tms', 'ep:van', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25701, 'TMS 首页', '', 2, 1, 25700, 'home', 'ep:data-board', 'tms/home/index', 'TmsHome', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25702, '首页查询', 'tms:home:query', 3, 1, 25701, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25703, '首页财务指标', 'tms:home:finance', 3, 2, 25701, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25704, '订单管理', '', 1, 2, 25700, 'order', 'ep:tickets', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25705, '运输订单', '', 2, 1, 25704, 'order', 'ep:document', 'tms/order/order/index', 'TmsOrder', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25706, '订单查询', 'tms:order:query', 3, 1, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25707, '订单创建', 'tms:order:create', 3, 2, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25708, '订单更新', 'tms:order:update', 3, 3, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25709, '订单受理', 'tms:order:accept', 3, 4, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25710, '订单取消', 'tms:order:cancel', 3, 5, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25711, '订单删除', 'tms:order:delete', 3, 6, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25712, '订单导入', 'tms:order:import', 3, 7, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25713, '订单导出', 'tms:order:export', 3, 8, 25705, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25714, '价格协议', '', 2, 2, 25704, 'price-agreement', 'ep:price-tag', 'tms/order/price-agreement/index', 'TmsPriceAgreement', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25715, '协议查询', 'tms:price-agreement:query', 3, 1, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25716, '协议创建', 'tms:price-agreement:create', 3, 2, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25717, '协议更新', 'tms:price-agreement:update', 3, 3, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25718, '协议状态变更', 'tms:price-agreement:update-status', 3, 4, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25719, '协议删除', 'tms:price-agreement:delete', 3, 5, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25720, '协议试算', 'tms:price-agreement:calculate', 3, 6, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25721, '协议导出', 'tms:price-agreement:export', 3, 7, 25714, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25722, '调度管理', '', 1, 3, 25700, 'dispatch', 'ep:operation', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25723, '调度工作台', '', 2, 1, 25722, 'workbench', 'ep:monitor', 'tms/dispatch/workbench/index', 'TmsDispatchWorkbench', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25724, '工作台查询', 'tms:dispatch-workbench:query', 3, 1, 25723, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25725, '派车单', '', 2, 2, 25722, 'trip', 'ep:van', 'tms/dispatch/trip/index', 'TmsTrip', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25726, '派车单查询', 'tms:trip:query', 3, 1, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25727, '派车单创建', 'tms:trip:create', 3, 2, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25728, '派车单更新', 'tms:trip:update', 3, 3, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25729, '派车单改派', 'tms:trip:reassign', 3, 4, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25730, '派车单实装修正', 'tms:trip:update-loaded', 3, 5, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25731, '派车单取消', 'tms:trip:cancel', 3, 6, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25732, '派车单发车', 'tms:trip:depart', 3, 7, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25733, '派车单站点操作', 'tms:trip:operate-stop', 3, 8, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25734, '派车单应付查看', 'tms:trip:query-cost', 3, 9, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25735, '派车单应付维护', 'tms:trip:update-cost', 3, 10, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25736, '派车单导出', 'tms:trip:export', 3, 11, 25725, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25737, '在途管理', '', 1, 4, 25700, 'transit', 'ep:location', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25738, '在途跟踪', '', 2, 1, 25737, 'track', 'ep:map-location', 'tms/transit/track/index', 'TmsTrackEvent', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25739, '在途节点查询', 'tms:track-event:query', 3, 1, 25738, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25740, '在途节点创建', 'tms:track-event:create', 3, 2, 25738, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25741, '在途节点签收', 'tms:track-event:sign', 3, 3, 25738, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25742, '回单管理', '', 2, 2, 25737, 'receipt', 'ep:document-checked', 'tms/transit/receipt/index', 'TmsReceipt', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25743, '回单查询', 'tms:receipt:query', 3, 1, 25742, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25744, '回单上传', 'tms:receipt:upload', 3, 2, 25742, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25745, '回单核收', 'tms:receipt:audit', 3, 3, 25742, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25746, '回单反核收', 'tms:receipt:cancel-confirm', 3, 4, 25742, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25748, '回单导出', 'tms:receipt:export', 3, 6, 25742, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25749, '异常理赔', '', 2, 3, 25737, 'exception', 'ep:warning', 'tms/transit/exception/index', 'TmsException', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25750, '异常查询', 'tms:exception:query', 3, 1, 25749, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25751, '异常创建', 'tms:exception:create', 3, 2, 25749, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25752, '异常定责', 'tms:exception:adjudicate', 3, 3, 25749, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25753, '异常关闭', 'tms:exception:close', 3, 4, 25749, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25754, '异常撤销定责', 'tms:exception:revoke', 3, 5, 25749, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25756, '财务结算', '', 1, 5, 25700, 'finance', 'ep:money', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25757, '费用与毛利', '', 2, 1, 25756, 'fee', 'ep:coin', 'tms/finance/fee/index', 'TmsFee', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25758, '费用查询', 'tms:fee:query', 3, 1, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25759, '费用创建', 'tms:fee:create', 3, 2, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25760, '费用更新', 'tms:fee:update', 3, 3, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25761, '费用删除', 'tms:fee:delete', 3, 4, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25762, '费用重新分摊', 'tms:fee:reallocate', 3, 5, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25763, '费用毛利查看', 'tms:fee:profit', 3, 6, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25764, '费用导出', 'tms:fee:export', 3, 7, 25757, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25765, '对账单', '', 2, 2, 25756, 'statement', 'ep:notebook', 'tms/finance/statement/index', 'TmsStatement', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25766, '对账单查询', 'tms:statement:query', 3, 1, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25767, '对账单创建', 'tms:statement:create', 3, 2, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25768, '对账单更新', 'tms:statement:update', 3, 3, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25769, '对账单删除', 'tms:statement:delete', 3, 4, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25770, '对账单确认', 'tms:statement:confirm', 3, 5, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25771, '对账单反确认', 'tms:statement:unconfirm', 3, 6, 25765, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25772, '收付款核销', '', 2, 3, 25756, 'payment', 'ep:wallet', 'tms/finance/payment/index', 'TmsPayment', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25773, '收付款查询', 'tms:payment:query', 3, 1, 25772, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25774, '收付款创建', 'tms:payment:create', 3, 2, 25772, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25775, '收付款更新', 'tms:payment:update', 3, 3, 25772, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25776, '收付款作废', 'tms:payment:void', 3, 4, 25772, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25777, '收付款导出', 'tms:payment:export', 3, 5, 25772, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25778, '基础数据', '', 1, 6, 25700, 'md', 'ep:files', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25779, '货主管理', '', 2, 1, 25778, 'customer', 'ep:office-building', 'tms/md/customer/index', 'TmsCustomer', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25780, '货主查询', 'tms:customer:query', 3, 1, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25781, '货主创建', 'tms:customer:create', 3, 2, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25782, '货主更新', 'tms:customer:update', 3, 3, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25783, '货主删除', 'tms:customer:delete', 3, 4, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25784, '货主导出', 'tms:customer:export', 3, 5, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25785, '协同账号查询', 'tms:party-user:query', 3, 6, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25786, '协同账号绑定', 'tms:party-user:bind', 3, 7, 25779, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25787, '承运商管理', '', 2, 2, 25778, 'carrier', 'ep:connection', 'tms/md/carrier/index', 'TmsCarrier', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25788, '承运商查询', 'tms:carrier:query', 3, 1, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25789, '承运商创建', 'tms:carrier:create', 3, 2, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25790, '承运商更新', 'tms:carrier:update', 3, 3, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25791, '承运商删除', 'tms:carrier:delete', 3, 4, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25792, '承运商收款账户维护', 'tms:carrier:update-bank', 3, 5, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25793, '承运商导出', 'tms:carrier:export', 3, 6, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25794, '证照查询', 'tms:cert:query', 3, 7, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25795, '证照创建', 'tms:cert:create', 3, 8, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25796, '证照更新', 'tms:cert:update', 3, 9, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25797, '证照删除', 'tms:cert:delete', 3, 10, 25787, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25798, '车辆管理', '', 2, 3, 25778, 'vehicle', 'ep:van', 'tms/md/vehicle/index', 'TmsVehicle', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25799, '车辆查询', 'tms:vehicle:query', 3, 1, 25798, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25800, '车辆创建', 'tms:vehicle:create', 3, 2, 25798, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25801, '车辆更新', 'tms:vehicle:update', 3, 3, 25798, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25802, '车辆删除', 'tms:vehicle:delete', 3, 4, 25798, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25803, '车辆导出', 'tms:vehicle:export', 3, 5, 25798, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25804, '司机管理', '', 2, 4, 25778, 'driver', 'ep:user', 'tms/md/driver/index', 'TmsDriver', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25805, '司机查询', 'tms:driver:query', 3, 1, 25804, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25806, '司机创建', 'tms:driver:create', 3, 2, 25804, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25807, '司机更新', 'tms:driver:update', 3, 3, 25804, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25808, '司机删除', 'tms:driver:delete', 3, 4, 25804, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25809, '司机导出', 'tms:driver:export', 3, 5, 25804, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25810, '货主门户', '', 1, 7, 25700, 'portal/shipper', 'ep:suitcase', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25811, '我的运单', '', 2, 1, 25810, 'order', 'ep:document-add', 'tms/portal/shipper/order/index', 'TmsShipperPortalOrder', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25812, '货主运单查询', 'tms:portal-shipper-order:query', 3, 1, 25811, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25813, '货主运单创建', 'tms:portal-shipper-order:create', 3, 2, 25811, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25814, '货主运单更新', 'tms:portal-shipper-order:update', 3, 3, 25811, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25815, '货主运单取消', 'tms:portal-shipper-order:cancel', 3, 4, 25811, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25816, '运输跟踪', '', 2, 2, 25810, 'transit', 'ep:map-location', 'tms/portal/shipper/transit/index', 'TmsShipperPortalTransit', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25817, '货主跟踪查询', 'tms:portal-shipper-transit:query', 3, 1, 25816, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25818, '货主跟踪下载', 'tms:portal-shipper-transit:download', 3, 2, 25816, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25819, '我的对账单', '', 2, 3, 25810, 'statement', 'ep:notebook', 'tms/portal/shipper/statement/index', 'TmsShipperPortalStatement', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25820, '货主对账单查询', 'tms:portal-shipper-statement:query', 3, 1, 25819, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25821, '货主对账单确认', 'tms:portal-shipper-statement:confirm', 3, 2, 25819, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25822, '货主对账单异议', 'tms:portal-shipper-statement:dispute', 3, 3, 25819, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25823, '货主对账单导出', 'tms:portal-shipper-statement:export', 3, 4, 25819, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25824, '司机端（移动端）', '', 1, 8, 25700, 'portal/driver', 'ep:iphone', '', '', 0, b'0', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25825, '司机任务查询', 'tms:portal-driver-task:query', 3, 1, 25824, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25826, '司机任务节点操作', 'tms:portal-driver-task:operate', 3, 2, 25824, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25827, '司机任务上传', 'tms:portal-driver-task:upload', 3, 3, 25824, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25828, '司机异常查询', 'tms:portal-driver-exception:query', 3, 4, 25824, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES (25829, '司机异常创建', 'tms:portal-driver-exception:create', 3, 5, 25824, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-24 00:00:00', '1', '2026-12-24 00:00:00', b'0');
