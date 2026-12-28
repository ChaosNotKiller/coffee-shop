-- 先删后建 testuse
-- drop table if exists t_order_item;
-- drop table if exists t_order;
-- drop table if exists t_product;
-- drop table if exists t_category;
-- drop table if exists t_spec_option;
-- drop table if exists t_spec_group;
-- drop table if exists t_user;

use coffee_shop;

create table t_user (
                        id          bigint       auto_increment primary key,
                        username    varchar(50)  not null,
                        password    varchar(64)  not null,
                        nickname    varchar(50)  not null,
                        phone       varchar(20),
                        role        varchar(20)  not null,
                        enabled     tinyint      not null default 1,
                        session_version int      not null default 0,
                        created_at  datetime     not null,
                        constraint uk_user_username unique (username)
) engine=InnoDB;

-- 商品分类
create table t_category (
                            id     bigint      auto_increment primary key,
                            name   varchar(50) not null,
                            sort   int         not null default 0
) engine=InnoDB;

create table t_product (
                           id           bigint        auto_increment primary key,
                           category_id  bigint        not null,
                           name         varchar(80)   not null,
                           description  varchar(255),
                           image_url    varchar(255),
                           base_price   decimal(10,2) not null,
                           status       varchar(10)   not null default 'ON',
                           sort         int           not null default 0,
                           created_at   datetime      not null
) engine=InnoDB;

create table t_spec_group (
                              id     bigint      auto_increment primary key,
                              code   varchar(20) not null,
                              name   varchar(50) not null,
                              sort   int         not null default 0
) engine=InnoDB;

create table t_spec_option (
                               id           bigint        auto_increment primary key,
                               group_id     bigint        not null,
                               label        varchar(50)   not null,
                               extra_price  decimal(10,2) not null default 0,
                               sort         int           not null default 0,
                               enabled      tinyint       not null default 1
) engine=InnoDB;

create table t_order (
                         id                  bigint        auto_increment primary key,
                         order_no            varchar(32)   not null,
                         user_id             bigint        not null,
                         status              varchar(20)   not null,
                         total_amount        decimal(10,2) not null,
                         remark              varchar(255),
                         pickup_no           varchar(10),
                         pickup_date         date,
                         paid_time           datetime,
                         accept_time         datetime,
                         finish_time         datetime,
                         cancel_time         datetime,
                         cancel_request      tinyint       not null default 0,
                         cancel_request_time datetime,
                         created_at          datetime      not null,
                         constraint uk_order_no unique (order_no)
) engine=InnoDB;

create table t_order_item (
                              id            bigint        auto_increment primary key,
                              order_id      bigint        not null,
                              product_id    bigint        not null,
                              product_name  varchar(80)   not null,
                              spec_text     varchar(200),
                              unit_price    decimal(10,2) not null,
                              quantity      int           not null,
                              subtotal      decimal(10,2) not null
) engine=InnoDB;


create index idx_product_category on t_product (category_id);
create index idx_spec_option_group on t_spec_option (group_id);
create index idx_order_user on t_order (user_id);
create index idx_order_status on t_order (status);
create index idx_order_item_order on t_order_item (order_id);
create index idx_order_item_product on t_order_item (product_id);

-- 外键
alter table t_spec_option
    add constraint fk_option_group foreign key (group_id) references t_spec_group(id) on delete restrict;
alter table t_product
    add constraint fk_product_category foreign key (category_id) references t_category(id) on delete restrict;
alter table t_order
    add constraint fk_order_user foreign key (user_id) references t_user(id) on delete restrict;
alter table t_order_item
    add constraint fk_item_order foreign key (order_id) references t_order(id) on delete restrict,
    add constraint fk_item_product foreign key (product_id) references t_product(id) on delete restrict;
