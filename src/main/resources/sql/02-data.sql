
use coffee_shop;

insert into t_category (name, sort) values
('经典咖啡', 1),
('拿铁系列', 2),
('果茶冰饮', 3);

insert into t_product (category_id, name, description, image_url, base_price, status, sort, created_at) values
(1, '美式咖啡',     '经典美式，冰热可选，清爽不腻',   '/img/p1.svg', 12.00, 'ON', 1, now()),
(1, '意式浓缩',     '双份浓缩，小小一杯提神醒脑',     '/img/p2.svg', 10.00, 'ON', 2, now()),
(2, '生椰拿铁',     '招牌爆款，椰香浓郁不齁甜',       '/img/p3.svg', 18.00, 'ON', 1, now()),
(2, '燕麦拿铁',     '燕麦奶打底，口感顺滑',           '/img/p4.svg', 17.00, 'ON', 2, now()),
(2, '香草拿铁',     '香草风味，甜度可调',             '/img/p5.svg', 16.00, 'ON', 3, now()),
(3, '青提茉莉冷萃', '青提果肉配茉莉冷萃，夏日限定',   '/img/p6.svg', 19.00, 'ON', 1, now()),
(3, '西柚气泡美式', '西柚果粒加气泡水，微酸带劲',     '/img/p7.svg', 16.00, 'ON', 2, now()),
(3, '芒果冰沙',     '新鲜芒果打成的冰沙，口感细腻',   '/img/p8.svg', 15.00, 'ON', 3, now());

insert into t_spec_group (code, name, sort) values
('CUP',   '杯型', 1),
('TEMP',  '温度', 2),
('SUGAR', '糖度', 3);

insert into t_spec_option (group_id, label, extra_price, sort, enabled) values
(1, '中杯',   0.00, 1, 1),
(1, '大杯',   3.00, 2, 1),
(2, '冰',     0.00, 1, 1),
(2, '热',     0.00, 2, 1),
(3, '无糖',   0.00, 1, 1),
(3, '三分糖', 0.00, 2, 1),
(3, '五分糖', 0.00, 3, 1),
(3, '七分糖', 0.00, 4, 1),
(3, '全糖',   0.00, 5, 1);

insert into t_user (username, password, nickname, phone, role, created_at) values
('admin',     'c69ca9cd77a8539df1b8d278839a954b3c42b2e50d4302685cbdee856299e3a7', '店长',     '13800000001', 'ADMIN',    now()),
('staff1',    'c69ca9cd77a8539df1b8d278839a954b3c42b2e50d4302685cbdee856299e3a7', '店员小王', '13800000002', 'STAFF',    now()),
('staff2',    'c69ca9cd77a8539df1b8d278839a954b3c42b2e50d4302685cbdee856299e3a7', '店员小张', '13800000003', 'STAFF',    now()),
('customer1', 'c69ca9cd77a8539df1b8d278839a954b3c42b2e50d4302685cbdee856299e3a7', '顾客小李', '13800000004', 'CUSTOMER', now()),
('customer2', 'c69ca9cd77a8539df1b8d278839a954b3c42b2e50d4302685cbdee856299e3a7', '顾客小陈', '13800000005', 'CUSTOMER', now());
