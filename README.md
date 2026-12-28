# 连锁咖啡点单系统

基于 Spring Boot + MyBatis + MySQL + 原生 HTML/CSS/JavaScript 实现的连锁咖啡自提点单系统，包含顾客端、店员端、管理端三个独立页面。

## 功能说明

### 顾客端

- 注册、登录、退出、修改昵称和手机号
- 按分类浏览商品，支持名称搜索和分页
- 选择杯型、温度、糖度，实时显示单价
- 购物车支持多商品、改数量、删除、清空、实时合计
- 提交订单并填写备注，订单初始状态为待支付
- 模拟支付，支付成功后生成当日取餐号
- 我的订单支持按状态筛选、分页和查看详情
- 待支付订单可直接取消；已支付且未接单可申请取消
- 订单详情展示商品明细和各状态时间节点

### 店员端

- 待接单、制作中、已完成三列订单看板
- 每 5 秒自动刷新
- 接单、完成制作
- 处理顾客的取消申请：同意取消或拒绝
- 展示取餐号、顾客信息、商品规格、数量和备注

### 管理端

- 商品新增、修改、删除、上下架
- 商品按分类、名称、状态筛选和分页
- 规格选项新增、修改加价、启用/停用
- 账号新增、修改、删除、分配角色、重置密码
- 订单按状态、日期、顾客筛选和分页
- 查看订单详情和时间节点

### 订单状态

```text
待支付 UNPAID -> 已支付 PAID -> 制作中 MAKING -> 已完成 DONE
待支付 UNPAID -> 已取消 CANCELLED
已支付 PAID（未接单）-> 申请取消 -> 店员确认 -> 已取消 CANCELLED
```

下单 15 分钟未支付会自动取消。支付接口带状态条件，同一订单不能重复支付。

## 技术栈

- 后端：Java 21、Spring Boot 4.2.0、MyBatis 4.1.0
- 数据库：MySQL 8.0
- 前端：原生 HTML、CSS、JavaScript
- 构建工具：Maven
- 会话认证：Servlet HttpSession + 自定义拦截器

## 项目结构

```text
coffee-shop
├── pom.xml
├── README.md
└── src
    ├── main
    │   ├── java/com/xingchen/coffeeshop
    │   │   ├── CoffeeShopApplication.java   启动类
    │   │   ├── common                    公共组件、权限拦截、异常处理
    │   │   ├── controller                控制器
    │   │   ├── service                   业务逻辑
    │   │   ├── mapper                    数据库访问
    │   │   ├── entity                    实体类
    │   │   └── dto                       请求参数
    │   └── resources
    │       ├── application.yml           项目配置
    │       ├── sql                       建库、建表、初始化数据
    │       └── static                    前端页面
    └── test
```

## 本地启动

### 1. 环境要求

- JDK 21 或更高版本
- Maven 3.9+
- MySQL 8.0

前端使用原生 HTML/CSS/JavaScript，不需要单独启动前端服务。

### 2. 初始化数据库

进入项目根目录，按顺序执行三个 SQL 脚本：

```bash
mysql -uroot -p --default-character-set=utf8mb4 < src/main/resources/sql/00-mysql-database.sql
mysql -uroot -p --default-character-set=utf8mb4 < src/main/resources/sql/01-schema.sql
mysql -uroot -p --default-character-set=utf8mb4 < src/main/resources/sql/02-data.sql
```

执行完成后：

- 数据库名：`coffee_shop`
- 初始数据：3 个分类、8 个商品、3 组规格、5 个测试账号

`01-schema.sql` 和 `02-data.sql` 只需首次初始化执行。如果库中已有表，重复执行会报表已存在。

### 3. 配置数据库连接

`application.yml` 中的账号密码使用 Spring Boot 占位符：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/coffee_shop?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD:}
```

`${变量名:默认值}` 表示优先读取同名环境变量，读不到才用冒号后的默认值。用户名默认 `root`（MySQL 通用账号，不算敏感信息）；密码没有默认值，必须通过下面的方式之一注入，避免写死在配置文件里泄露。

**方式一：IDEA 运行配置（推荐）**

1. 打开 `Run/Debug Configurations`，选中 `CoffeeShopApplication`；
2. 点击「修改选项(M)」→ 勾选「环境变量」（Environment variables）；
3. 在新增的环境变量框中填写 `DB_PASSWORD=你的MySQL密码`，如有需要可同时填 `DB_USERNAME`；
4. 保存后重新启动应用。

**方式二：PowerShell 环境变量**

```powershell
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "你的MySQL密码"
mvn spring-boot:run
```

仅对当前终端会话生效。

**方式三：启动参数直接覆盖**

```bash
java -jar target/coffee-shop-0.0.1-SNAPSHOT.jar --spring.datasource.password=你的MySQL密码
```

如果本机 MySQL 的连接地址、端口或库名不同，也需要同步修改上面 `url` 中的 `localhost:3306/coffee_shop` 部分。

### 4. 启动项目

方式一：使用 IDEA

1. 用 IDEA 打开项目根目录；
2. 确认 Project SDK 为 JDK 21 或更高版本；
3. 等待 Maven 依赖加载完成；
4. 运行 `CoffeeShopApplication` 的 `main` 方法。

方式二：命令行启动：

```bash
mvn spring-boot:run
```

方式三：先打包再运行：

```bash
mvn clean package
java -jar target/coffee-shop-0.0.1-SNAPSHOT.jar
```

启动成功后访问：<http://localhost:8080/>

## 访问地址

| 端 | 地址 | 说明 |
| --- | --- | --- |
| 首页 | <http://localhost:8080/> | 已登录按角色跳转，未登录去登录页 |
| 登录页 | <http://localhost:8080/login.html> | 三种角色统一登录 |
| 顾客端 | <http://localhost:8080/customer.html> | 顾客使用 |
| 店员端 | <http://localhost:8080/staff.html> | 店员使用 |
| 管理端 | <http://localhost:8080/admin.html> | 管理员使用 |

## 测试账号

初始密码均为 `123456`。

| 账号 | 密码 | 角色 | 说明 |
| --- | --- | --- | --- |
| admin | 123456 | 管理员 | 管理端 |
| staff1 | 123456 | 店员 | 店员端 |
| staff2 | 123456 | 店员 | 店员端 |
| customer1 | 123456 | 顾客 | 顾客端 |
| customer2 | 123456 | 顾客 | 顾客端 |

## 权限说明

- 未登录访问受保护接口返回 `401`；
- `/api/admin/**` 只允许 `ADMIN`；
- `/api/staff/**` 只允许 `STAFF`；
- `/api/orders/**` 只允许 `CUSTOMER`；
- 账号被删除或角色被修改后，旧的登录 session 会失效，需要重新登录；
- 登录接口、注册接口、商品浏览、分类和规格查询为公开接口；
- 顾客只能查看和操作自己的订单。

## 接口清单

接口统一返回格式：

```json
{
  "code": 0,
  "msg": "ok",
  "data": {}
}
```

`code = 0` 表示成功，非 0 表示失败。常见 HTTP 状态码：`401` 未登录或会话失效，`403` 无权限，`400` 参数或业务校验失败，`500` 服务器异常。

### 认证与账号

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/auth/login` | 公开 | 登录，成功后写入 session |
| POST | `/api/auth/register` | 公开 | 顾客注册 |
| POST | `/api/auth/logout` | 登录 | 退出登录 |
| GET | `/api/auth/me` | 登录 | 获取当前登录用户 |
| PUT | `/api/auth/profile` | 登录 | 修改昵称、手机号 |

### 商品与规格

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/categories` | 公开 | 分类列表 |
| GET | `/api/specs` | 公开 | 已启用的规格组和选项 |
| GET | `/api/products?categoryId=&keyword=&page=&size=` | 公开 | 上架商品分页查询 |
| GET | `/api/products/{id}` | 公开 | 商品详情 |

### 顾客订单

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/orders` | CUSTOMER | 提交订单 |
| POST | `/api/orders/{id}/pay` | CUSTOMER | 模拟支付 |
| POST | `/api/orders/{id}/cancel` | CUSTOMER | 取消待支付订单 |
| POST | `/api/orders/{id}/cancel-request` | CUSTOMER | 申请取消已支付订单 |
| GET | `/api/orders?status=&page=&size=` | CUSTOMER | 我的订单分页查询 |
| GET | `/api/orders/{id}` | CUSTOMER | 我的订单详情 |

### 店员订单

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/staff/orders?status=` | STAFF | 查询订单，只支持 PAID/MAKING/DONE |
| POST | `/api/staff/orders/{id}/accept` | STAFF | 接单，订单变为制作中 |
| POST | `/api/staff/orders/{id}/finish` | STAFF | 完成制作 |
| POST | `/api/staff/orders/{id}/cancel` | STAFF | 同意取消申请 |
| POST | `/api/staff/orders/{id}/reject-cancel` | STAFF | 拒绝取消申请 |

### 管理端商品与规格

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/admin/products?categoryId=&keyword=&status=&page=&size=` | ADMIN | 商品分页查询 |
| POST | `/api/admin/products` | ADMIN | 新增商品 |
| PUT | `/api/admin/products/{id}` | ADMIN | 修改商品 |
| PUT | `/api/admin/products/{id}/status` | ADMIN | 上架或下架 |
| DELETE | `/api/admin/products/{id}` | ADMIN | 删除商品 |
| GET | `/api/admin/specs` | ADMIN | 查询全部规格及选项 |
| PUT | `/api/admin/spec-options/{id}` | ADMIN | 修改规格选项名称、加价、启用状态 |
| POST | `/api/admin/spec-options` | ADMIN | 新增规格选项 |

### 管理端账号

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/admin/users?keyword=&role=&page=&size=` | ADMIN | 账号分页查询 |
| POST | `/api/admin/users` | ADMIN | 新增账号 |
| PUT | `/api/admin/users/{id}` | ADMIN | 修改账号角色、昵称、手机号 |
| PUT | `/api/admin/users/{id}/password` | ADMIN | 重置密码 |
| DELETE | `/api/admin/users/{id}` | ADMIN | 删除账号 |

### 管理端订单

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/admin/orders?status=&date=&keyword=&page=&size=` | ADMIN | 订单分页查询 |
| GET | `/api/admin/orders/{id}` | ADMIN | 订单详情 |

## 数据库表

| 表名 | 说明 |
| --- | --- |
| `t_user` | 用户账号，角色为 CUSTOMER/STAFF/ADMIN |
| `t_category` | 商品分类 |
| `t_product` | 商品信息 |
| `t_spec_group` | 规格组：杯型、温度、糖度 |
| `t_spec_option` | 规格选项、加价和启用状态 |
| `t_order` | 订单主表、状态、金额、取餐号和时间节点 |
| `t_order_item` | 订单明细，记录商品名称、规格文本、单价、数量、小计 |

## 当前范围说明

本项目完成：

- 必做功能：账号与权限、商品与规格、点单与下单、订单与制作、订单管理；
- 选做/扩展：模拟支付、下单 15 分钟未支付自动取消、外键以及用户逻辑删除（有订单停用 无订单关联则删除）；
- 未完成：支付记录及管理端按日期查询、部署上线、每日库存、优惠券、销售看板、图片上传、一键叫号。



本项目有使用AI辅助 前端为AI辅助生成；SQL语句 mapper部分在ai辅助下生成；部分bug 代码检查也使用了AI辅助
支付功能当前为模拟支付，不接入真实第三方支付接口。
