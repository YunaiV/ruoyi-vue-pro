CREATE TABLE IF NOT EXISTS tms_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    no VARCHAR(32) NOT NULL,
    transport_mode TINYINT NOT NULL DEFAULT 1,
    source_type TINYINT NOT NULL DEFAULT 1,
    source_no VARCHAR(64) DEFAULT NULL,
    customer_id BIGINT NOT NULL,
    customer_name VARCHAR(128) NOT NULL,
    goods_type TINYINT DEFAULT NULL,
    require_pickup_time DATETIME DEFAULT NULL,
    require_delivery_time DATETIME DEFAULT NULL,
    require_vehicle_type TINYINT DEFAULT NULL,
    customer_remark VARCHAR(512) DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    sender_name VARCHAR(128) NOT NULL,
    sender_contact VARCHAR(64) DEFAULT NULL,
    sender_mobile VARCHAR(32) NOT NULL,
    sender_area_id INT DEFAULT NULL,
    sender_address VARCHAR(256) NOT NULL,
    receiver_name VARCHAR(128) NOT NULL,
    receiver_contact VARCHAR(64) DEFAULT NULL,
    receiver_mobile VARCHAR(32) NOT NULL,
    receiver_area_id INT DEFAULT NULL,
    receiver_address VARCHAR(256) NOT NULL,
    measure_type TINYINT NOT NULL DEFAULT 1,
    planned_count INT NOT NULL DEFAULT 0,
    planned_weight DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    planned_volume DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    planned_measure DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    dispatched_measure DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    price_agreement_id BIGINT DEFAULT NULL,
    receivable_amount BIGINT NOT NULL DEFAULT 0,
    settlement_method TINYINT NOT NULL DEFAULT 3,
    settlement_status TINYINT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 10,
    accept_time DATETIME DEFAULT NULL,
    cancel_reason VARCHAR(256) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 运输订单主表';

CREATE INDEX IF NOT EXISTS idx_tms_order_no ON tms_order (tenant_id, no);

CREATE TABLE IF NOT EXISTS tms_order_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    goods_code VARCHAR(64) DEFAULT NULL,
    goods_name VARCHAR(128) NOT NULL,
    goods_standard VARCHAR(128) DEFAULT NULL,
    package_type VARCHAR(32) DEFAULT NULL,
    count INT NOT NULL DEFAULT 0,
    weight DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    volume DECIMAL(12,3) NOT NULL DEFAULT 0.000,
    amount BIGINT DEFAULT NULL,
    remark VARCHAR(256) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 运输订单货物明细表';

CREATE TABLE IF NOT EXISTS tms_price_agreement (
    id bigint NOT NULL AUTO_INCREMENT,
    no varchar(64) NOT NULL,
    name varchar(128) NOT NULL,
    direction tinyint NOT NULL,
    partner_id bigint NOT NULL,
    effective_start_date date NOT NULL,
    effective_end_date date NOT NULL,
    status tinyint NOT NULL DEFAULT 1,
    loss_tolerance decimal(7,3) DEFAULT NULL,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 价格协议表';

CREATE INDEX IF NOT EXISTS idx_tms_price_agreement_no ON tms_price_agreement (tenant_id, no);

CREATE TABLE IF NOT EXISTS tms_price_agreement_item (
    id bigint NOT NULL AUTO_INCREMENT,
    agreement_id bigint NOT NULL,
    sort int NOT NULL DEFAULT 0,
    start_area_id int DEFAULT NULL,
    end_area_id int DEFAULT NULL,
    goods_type tinyint DEFAULT NULL,
    vehicle_type tinyint DEFAULT NULL,
    price_type tinyint NOT NULL,
    measure_min decimal(12, 3) NOT NULL DEFAULT 0,
    measure_max decimal(12, 3) DEFAULT NULL,
    unit_price bigint NOT NULL,
    min_price bigint NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 价格协议明细表';

CREATE TABLE IF NOT EXISTS tms_trip (
    id bigint NOT NULL AUTO_INCREMENT,
    no varchar(64) NOT NULL,
    status tinyint NOT NULL DEFAULT 10,
    carrier_id bigint DEFAULT NULL,
    price_agreement_id bigint DEFAULT NULL,
    vehicle_id bigint NOT NULL,
    vehicle_no varchar(20) NOT NULL,
    trailer_id bigint DEFAULT NULL,
    trailer_no varchar(20) DEFAULT NULL,
    driver_id bigint NOT NULL,
    driver_name varchar(64) NOT NULL,
    driver_mobile varchar(20) DEFAULT NULL,
    plan_depart_time datetime NOT NULL,
    depart_time datetime DEFAULT NULL,
    finish_time datetime DEFAULT NULL,
    cost_allocate_rule tinyint NOT NULL DEFAULT 1,
    shared_cost bigint NOT NULL DEFAULT 0,
    cancel_time datetime DEFAULT NULL,
    cancel_reason varchar(255) DEFAULT NULL,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 派车单表';

CREATE INDEX IF NOT EXISTS idx_tms_trip_no ON tms_trip (tenant_id, no);

CREATE TABLE IF NOT EXISTS tms_trip_stop (
    id bigint NOT NULL AUTO_INCREMENT,
    trip_id bigint NOT NULL,
    sort int NOT NULL,
    type tinyint NOT NULL,
    status tinyint NOT NULL DEFAULT 10,
    area_id int NOT NULL,
    address varchar(255) NOT NULL,
    contact_name varchar(64) DEFAULT NULL,
    contact_mobile varchar(20) DEFAULT NULL,
    plan_arrive_time datetime DEFAULT NULL,
    arrive_time datetime DEFAULT NULL,
    finish_time datetime DEFAULT NULL,
    voucher_urls varchar(2048) DEFAULT NULL,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 派车单经停站表';

CREATE TABLE IF NOT EXISTS tms_trip_order (
    id bigint NOT NULL AUTO_INCREMENT,
    trip_id bigint NOT NULL,
    order_id bigint NOT NULL,
    load_stop_id bigint NOT NULL,
    unload_stop_id bigint NOT NULL,
    loaded_measure decimal(12, 3) NOT NULL,
    loaded_weight decimal(12, 3) DEFAULT NULL,
    loaded_volume decimal(12, 3) DEFAULT NULL,
    loaded_count int DEFAULT NULL,
    unloaded_measure decimal(12, 3) DEFAULT NULL,
    allocated_cost bigint NOT NULL DEFAULT 0,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 派车单订单关联表';

CREATE TABLE IF NOT EXISTS tms_track_event (
    id BIGINT NOT NULL AUTO_INCREMENT,
    trip_id BIGINT NOT NULL,
    order_id BIGINT DEFAULT NULL,
    event_type TINYINT NOT NULL,
    event_time DATETIME NOT NULL,
    operator_source TINYINT NOT NULL,
    longitude DECIMAL(10,6) DEFAULT NULL,
    latitude DECIMAL(10,6) DEFAULT NULL,
    address VARCHAR(255) DEFAULT NULL,
    file_urls VARCHAR(2000) DEFAULT NULL,
    remark VARCHAR(500) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 在途节点表';


CREATE TABLE IF NOT EXISTS tms_receipt (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    trip_id BIGINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0,
    sign_time DATETIME NOT NULL,
    signer_name VARCHAR(64) DEFAULT NULL,
    file_urls VARCHAR(2000) DEFAULT NULL,
    pound_file_urls VARCHAR(2000) DEFAULT NULL,
    load_weight DECIMAL(12,3) DEFAULT NULL,
    receive_weight DECIMAL(12,3) DEFAULT NULL,
    loss_tolerance DECIMAL(7,3) DEFAULT NULL,
    audit_user_id BIGINT DEFAULT NULL,
    audit_time DATETIME DEFAULT NULL,
    audit_remark VARCHAR(500) DEFAULT NULL,
    remark VARCHAR(500) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 回单表';

CREATE INDEX IF NOT EXISTS idx_tms_receipt_order_trip ON tms_receipt (tenant_id, order_id, trip_id);

CREATE TABLE IF NOT EXISTS tms_exception (
    id BIGINT NOT NULL AUTO_INCREMENT,
    no VARCHAR(32) NOT NULL,
    order_id BIGINT DEFAULT NULL,
    trip_id BIGINT DEFAULT NULL,
    type TINYINT NOT NULL,
    occur_time DATETIME NOT NULL,
    description VARCHAR(1000) NOT NULL,
    file_urls VARCHAR(2000) DEFAULT NULL,
    report_source TINYINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0,
    liable_type TINYINT DEFAULT NULL,
    liable_id BIGINT DEFAULT NULL,
    audit_user_id BIGINT DEFAULT NULL,
    audit_time DATETIME DEFAULT NULL,
    audit_remark VARCHAR(500) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 异常理赔表';

CREATE INDEX IF NOT EXISTS idx_tms_exception_no ON tms_exception (tenant_id, no);


CREATE TABLE IF NOT EXISTS tms_fee (
    id BIGINT NOT NULL AUTO_INCREMENT,
    direction TINYINT NOT NULL,
    order_id BIGINT DEFAULT NULL,
    trip_id BIGINT DEFAULT NULL,
    party_type TINYINT DEFAULT NULL,
    party_id BIGINT DEFAULT NULL,
    party_name VARCHAR(64) DEFAULT NULL,
    fee_type TINYINT NOT NULL,
    source_type TINYINT NOT NULL,
    source_id BIGINT DEFAULT NULL,
    amount BIGINT NOT NULL,
    need_receipt_status BIT NOT NULL DEFAULT TRUE,
    price_agreement_item_id BIGINT DEFAULT NULL,
    unit_price BIGINT DEFAULT NULL,
    occur_time DATETIME NOT NULL,
    statement_id BIGINT DEFAULT NULL,
    voucher_urls VARCHAR(2000) DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 费用流水';

CREATE TABLE IF NOT EXISTS tms_statement (
    id BIGINT NOT NULL AUTO_INCREMENT,
    no VARCHAR(32) NOT NULL,
    direction TINYINT NOT NULL,
    party_type TINYINT NOT NULL,
    party_id BIGINT NOT NULL,
    party_name VARCHAR(64) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    due_date DATE DEFAULT NULL,
    fee_amount BIGINT NOT NULL DEFAULT 0,
    net_amount BIGINT NOT NULL DEFAULT 0,
    paid_amount BIGINT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 10,
    settlement_status TINYINT NOT NULL DEFAULT 0,
    confirm_user_id BIGINT DEFAULT NULL,
    confirm_time DATETIME DEFAULT NULL,
    customer_confirm_time DATETIME DEFAULT NULL,
    customer_confirm_status TINYINT NOT NULL DEFAULT 0,
    dispute_reason VARCHAR(500) DEFAULT NULL,
    dispute_time DATETIME DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 对账单';

CREATE INDEX IF NOT EXISTS idx_tms_statement_no ON tms_statement (tenant_id, no);

CREATE TABLE IF NOT EXISTS tms_statement_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    statement_id BIGINT NOT NULL,
    item_type TINYINT NOT NULL,
    fee_id BIGINT DEFAULT NULL,
    amount BIGINT NOT NULL,
    adjust_reason TINYINT DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 对账单明细';

CREATE TABLE IF NOT EXISTS tms_payment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    no VARCHAR(32) NOT NULL,
    direction TINYINT NOT NULL,
    party_type TINYINT NOT NULL,
    party_id BIGINT NOT NULL,
    party_name VARCHAR(64) NOT NULL,
    amount BIGINT NOT NULL,
    payment_method TINYINT NOT NULL,
    bank_flow_no VARCHAR(64) DEFAULT NULL,
    payment_time DATETIME NOT NULL,
    voucher_urls VARCHAR(2000) DEFAULT NULL,
    status TINYINT NOT NULL DEFAULT 10,
    void_user_id BIGINT DEFAULT NULL,
    void_time DATETIME DEFAULT NULL,
    void_reason VARCHAR(255) DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 收付款单';

CREATE INDEX IF NOT EXISTS idx_tms_payment_no ON tms_payment (tenant_id, no);

CREATE TABLE IF NOT EXISTS tms_payment_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payment_id BIGINT NOT NULL,
    statement_id BIGINT NOT NULL,
    amount BIGINT NOT NULL,
    creator VARCHAR(64) DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BIT NOT NULL DEFAULT FALSE,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 收付款核销明细';

CREATE INDEX IF NOT EXISTS idx_tms_payment_item ON tms_payment_item (payment_id, statement_id);

CREATE TABLE IF NOT EXISTS tms_customer (
    id bigint NOT NULL AUTO_INCREMENT,
    code varchar(32) NOT NULL,
    name varchar(128) NOT NULL,
    short_name varchar(64) DEFAULT NULL,
    tax_no varchar(32) DEFAULT NULL,
    contact_name varchar(64) DEFAULT NULL,
    contact_mobile varchar(20) DEFAULT NULL,
    settlement_method tinyint NOT NULL,
    account_period_days int NOT NULL DEFAULT 0,
    credit_limit bigint DEFAULT NULL,
    principal_user_id bigint DEFAULT NULL,
    status tinyint NOT NULL DEFAULT 0,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 货主';

CREATE TABLE IF NOT EXISTS tms_customer_address (
    id bigint NOT NULL AUTO_INCREMENT,
    customer_id bigint NOT NULL,
    address_type tinyint NOT NULL,
    site_name varchar(128) DEFAULT NULL,
    contact_name varchar(64) NOT NULL,
    contact_mobile varchar(20) NOT NULL,
    area_id int NOT NULL,
    address varchar(255) NOT NULL,
    default_status bit NOT NULL DEFAULT FALSE,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 货主常用地址';

CREATE TABLE IF NOT EXISTS tms_party_user (
    id bigint NOT NULL AUTO_INCREMENT,
    party_type tinyint NOT NULL,
    party_id bigint NOT NULL,
    user_id bigint NOT NULL,
    status tinyint NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 协同账号绑定';

CREATE INDEX IF NOT EXISTS idx_tms_party_user_bind ON tms_party_user (tenant_id, user_id, party_type, party_id);

CREATE TABLE IF NOT EXISTS tms_carrier (
    id bigint NOT NULL AUTO_INCREMENT,
    code varchar(32) NOT NULL,
    name varchar(128) NOT NULL,
    carrier_type tinyint NOT NULL,
    tax_no varchar(32) DEFAULT NULL,
    contact_name varchar(64) NOT NULL,
    contact_mobile varchar(20) NOT NULL,
    settlement_method tinyint NOT NULL,
    account_period_days int NOT NULL DEFAULT 0,
    bank_account_name varchar(128) DEFAULT NULL,
    bank_name varchar(128) DEFAULT NULL,
    bank_account varchar(64) DEFAULT NULL,
    status tinyint NOT NULL DEFAULT 0,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 承运商';

CREATE TABLE IF NOT EXISTS tms_cert (
    id bigint NOT NULL AUTO_INCREMENT,
    owner_type tinyint NOT NULL,
    owner_id bigint NOT NULL,
    certificate_type tinyint NOT NULL,
    certificate_no varchar(64) DEFAULT NULL,
    issuer varchar(128) DEFAULT NULL,
    start_date date DEFAULT NULL,
    expire_date date DEFAULT NULL,
    file_urls varchar(2048) DEFAULT NULL,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 运力证照';

CREATE TABLE IF NOT EXISTS tms_vehicle (
    id bigint NOT NULL AUTO_INCREMENT,
    plate_no varchar(16) NOT NULL,
    plate_color tinyint NOT NULL,
    vehicle_category tinyint NOT NULL,
    ownership_type tinyint NOT NULL,
    carrier_id bigint DEFAULT NULL,
    vehicle_type tinyint NOT NULL,
    vehicle_length decimal(6,2) DEFAULT NULL,
    load_weight decimal(10,3) DEFAULT NULL,
    load_volume decimal(10,3) DEFAULT NULL,
    gross_weight decimal(10,3) DEFAULT NULL,
    traction_weight decimal(10,3) DEFAULT NULL,
    default_trailer_id bigint DEFAULT NULL,
    vin varchar(32) DEFAULT NULL,
    status tinyint NOT NULL DEFAULT 0,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 车辆';

CREATE TABLE IF NOT EXISTS tms_driver (
    id bigint NOT NULL AUTO_INCREMENT,
    name varchar(64) NOT NULL,
    mobile varchar(20) NOT NULL,
    id_card_no varchar(32) DEFAULT NULL,
    ownership_type tinyint NOT NULL,
    carrier_id bigint DEFAULT NULL,
    license_type varchar(16) NOT NULL,
    default_vehicle_id bigint DEFAULT NULL,
    status tinyint NOT NULL DEFAULT 0,
    remark varchar(500) DEFAULT NULL,
    creator varchar(64) DEFAULT '',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted bit NOT NULL DEFAULT FALSE,
    tenant_id bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) COMMENT 'TMS 司机';
