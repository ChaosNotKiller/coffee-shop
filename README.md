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

### AI 助手（v2.5）

三个端页面右下角都提供「AI 助手」浮窗，后端通过 OpenAI Chat Completions 兼容接口调用大模型，并且只把后端白名单里的工具提供给模型：

- 顾客：可以查商品、查规格、查自己的订单，并让助手生成点单草稿；说“随便来一个”“你帮我选”“推荐一杯”等即授权推荐，未指定项按真实菜单和启用规格补齐，换杯会替换旧草稿；草稿只预览算价、不下单，顾客可选择「加入购物车」或「新开一单」再手动确认，不影响已有购物车，支付仍需到「我的订单」手动操作
- 店员 / 管理员：只能查询商品、规格和权限范围内的订单，不能生成草稿、代客下单或修改订单，直接调用确认接口返回 403
- 模型只负责理解问题和发起工具调用；工具能否执行、能查谁的数据由后端按登录 Session 的角色判断，金额由后端按数据库实时价格重新计算
- 需要支持工具调用（function calling）的模型；没有配置 API Key 时项目仍可正常启动和点单，只有 AI 对话会返回 503 提示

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
- AI 助手：OpenAI Chat Completions 兼容接口（默认阿里云百炼 compatible-mode），使用 JDK 21 内置 `HttpClient`，无额外第三方 SDK 依赖

## 项目结构

```text
coffee-shop
├── pom.xml
├── README.md
├── start.bat                               Windows 启动脚本
├── start.sh                                Linux/macOS 启动脚本
└── src
    ├── main
    │   ├── java/com/xingchen/coffeeshop
    │   │   ├── CoffeeShopApplication.java   启动类
    │   │   ├── agent                     AI 助手模块
    │   │   │   ├── controller            AgentController：/api/agent 聊天与确认下单接口
    │   │   │   ├── dto                   AgentInput：模型与前端入参校验
    │   │   │   ├── llm                   OpenAiCompatibleClient：调用大模型
    │   │   │   ├── service               AgentService：提示词、工具循环、会话历史与草稿
    │   │   │   └── tool                  ToolDefinitions 工具声明、AgentTools 工具执行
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

`application.yml` 中的数据库连接使用 Spring Boot 占位符，主机、端口、用户名、密码都可以通过环境变量覆盖：

```yaml
spring:
  datasource:
    url: jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/coffee_shop?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD:12345678}
```

`${变量名:默认值}` 表示优先读取同名环境变量，读不到才用冒号后的默认值。可用变量如下：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `DB_HOST` | `localhost` | MySQL 主机地址 |
| `DB_PORT` | `3306` | MySQL 端口 |
| `DB_USERNAME` | `root` | MySQL 用户名 |
| `DB_PASSWORD` | `12345678` | MySQL 密码 |

默认值只是方便本机开发，部署到其他机器时建议通过环境变量或启动参数覆盖，不要把真实密码写进仓库。

**方式一：使用启动脚本（推荐）**

项目根目录提供 Windows 和 Linux/macOS 两个启动脚本：

```bat
start.bat
```

```bash
chmod +x start.sh
./start.sh
```

`start.bat` 会先读取环境变量（数据库变量和 AI 的三个变量都可以在脚本顶部同一处设置默认值，也可提前用系统环境变量覆盖；AI 变量含义见下面「配置 AI 助手」），再从 `pom.xml` 读取项目版本号（当前为 `v2.5.4`），优先启动版本一致的 `target\coffee-shop-<版本>.jar`，避免 `target` 里同时留有旧版本 jar 时误启动旧包；对应版本的 jar 不存在时会尝试执行 `mvn -q -DskipTests package` 重新打包，如果本机没有安装 Maven 则会提示先用 IDEA 的 Maven 面板执行 `package`。启动前会打印当前数据库连接和 AI 配置状态（只显示 Key 是否已配置，不打印 Key 内容）。`start.sh` 仍按修改时间选择 `target` 下最新的 jar。

注意脚本不会自动检测源码是否改动，同一版本改完代码后请先在 IDEA 里重新打包（或命令行执行 `mvn clean package`），再运行脚本。连接信息不同时，先设置环境变量再运行：

```powershell
# PowerShell 示例
$env:DB_HOST = "192.168.1.10"
$env:DB_PORT = "3306"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "你的MySQL密码"
.\start.bat
```

```bash
# Linux/macOS 示例
DB_HOST=192.168.1.10 DB_PORT=3306 DB_USERNAME=root DB_PASSWORD=你的MySQL密码 ./start.sh
```

脚本后面的参数会原样传给 `java -jar`，例如临时用启动参数覆盖全部连接信息：

```bat
start.bat --spring.datasource.url="jdbc:mysql://192.168.1.10:3306/coffee_shop?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" --spring.datasource.username=root --spring.datasource.password=你的MySQL密码
```

**方式二：IDEA 运行配置**

1. 打开 `Run/Debug Configurations`，选中 `CoffeeShopApplication`；
2. 点击「修改选项(M)」→ 勾选「环境变量」（Environment variables）；
3. 在新增的环境变量框中填写 `DB_HOST=localhost`、`DB_PORT=3306`、`DB_USERNAME=root`、`DB_PASSWORD=你的MySQL密码`（不需要覆盖的可以不填）；
4. 保存后重新启动应用。

**方式三：PowerShell 环境变量**

```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "3306"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "你的MySQL密码"
mvn spring-boot:run
```

仅对当前终端会话生效。

**方式四：启动参数直接覆盖**

```bash
java -jar target/coffee-shop-v2.5.4.jar \
  --spring.datasource.url="jdbc:mysql://192.168.1.10:3306/coffee_shop?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" \
  --spring.datasource.username=root \
  --spring.datasource.password=你的MySQL密码
```

说明：`DB_HOST` 和 `DB_PORT` 在 `application.yml` 中拼进 JDBC URL，启动参数方式需要直接覆盖完整的 `spring.datasource.url`；用户名和密码分别对应 `spring.datasource.username`、`spring.datasource.password`。

如果本机 MySQL 的连接地址、端口或库名不同，优先通过 `DB_HOST`、`DB_PORT` 环境变量指定；库名需要在 `application.yml` 的 `url` 中手动修改 `coffee_shop` 部分。

### 4. 配置 AI 助手（可选）

AI 助手只需要填 3 个环境变量：接口地址、API Key、模型名；不填时默认连接阿里云百炼。`application.yml` 的 `coffee.agent` 段如下：

```yaml
coffee:
  agent:
    enabled: true
    provider: ${LLM_PROVIDER:auto}
    base-url: ${OPENAI_BASE_URL:https://dashscope.aliyuncs.com/compatible-mode/v1}
    api-key: ${OPENAI_API_KEY:}
    model: ${OPENAI_MODEL:deepseek-v4.1-flash-1214}
    timeout-seconds: 60
    send-thinking-flag: true
```

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `OPENAI_BASE_URL` | 百炼兼容地址 `https://dashscope.aliyuncs.com/compatible-mode/v1` | 接口根地址，代码会自动在末尾补 `/chat/completions` |
| `OPENAI_API_KEY` | 空 | 模型平台 API Key，不要写进源码或提交到仓库 |
| `OPENAI_MODEL` | `deepseek-v4.1-flash-1214` | 模型名称，需要支持工具调用（function calling） |

说明：

- 这三个变量适用于任何 OpenAI Chat Completions 兼容平台（百炼、DeepSeek、OpenAI 等），只是地址、Key、模型名不同；
- `provider` 默认 `auto`，会按 `OPENAI_BASE_URL` 的域名自动判断是不是百炼：只有百炼才会发送 `enable_thinking=false`（关闭思考模式，`send-thinking-flag` 默认 `true`，模型不支持该参数时改为 `false`），普通 OpenAI 兼容平台不会收到这个专有参数，不需要手动设置；
- `enabled=false` 时 AI 助手整体关闭，聊天接口返回 503；`timeout-seconds` 为单次模型请求超时秒数；
- 不配置 `OPENAI_API_KEY` 项目也能正常启动和点单，只有点击 AI 助手时会提示未配置 Key（503）；
- 模型接口超时、Key 无效、欠费或限流时，后端会转换成中文提示返回，不影响普通点单。

配置示例（先设置环境变量，再执行 `start.bat`）：

```bat
rem 用百炼：只需要 Key，地址和模型用默认值
set OPENAI_API_KEY=你的APIKey
start.bat
```

```powershell
# 用其他 OpenAI 兼容平台：填地址、Key、模型名即可，provider 会自动识别
$env:OPENAI_BASE_URL = "https://api.deepseek.com/v1"
$env:OPENAI_API_KEY = "你的APIKey"
$env:OPENAI_MODEL = "deepseek-chat"
.\start.bat
```

如果使用百炼但地址走了自己的代理域名导致自动识别不到，可额外设置 `LLM_PROVIDER=bailian`。

### 5. 启动项目

方式一：使用 IDEA

1. 用 IDEA 打开项目根目录；
2. 确认 Project SDK 为 JDK 21 或更高版本；
3. 等待 Maven 依赖加载完成；
4. 运行 `CoffeeShopApplication` 的 `main` 方法。

方式二：双击 `start.bat`（Windows）或执行 `start.sh`（Linux/macOS），脚本会自动设置数据库环境变量默认值、查找 jar 并在需要时自动打包，详见上面「配置数据库连接」。

方式三：命令行启动：

```bash
mvn spring-boot:run
```

方式四：先打包再运行：

```bash
mvn clean package
java -jar target/coffee-shop-v2.5.4.jar
```

jar 文件名由 `pom.xml` 中的 `<artifactId>` 和 `<version>` 决定，当前为 `coffee-shop-v2.5.4.jar`。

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
- `/api/agent/**` 需要登录；AI 助手按登录角色下发工具白名单，只有 `CUSTOMER` 可以生成点单草稿和调用确认下单接口；
- 模型只能发起工具调用建议，工具是否执行、能查哪些数据由后端按 Session 角色再次校验；
- 账号被停用、启用或角色被修改后，旧的登录 session 会失效，需要重新登录；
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

### AI 助手

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/agent/chat` | CUSTOMER / STAFF / ADMIN（需登录） | 发送消息给 AI 助手，请求体 `{"message": "..."}`（1~500 字）；顾客可能同时返回 `draft` 点单草稿（不写库） |
| POST | `/api/agent/orders/confirm` | CUSTOMER | 顾客手动确认草稿下单，请求体 `{"remark": "", "items": [{"productId": 1, "quantity": 1, "specOptionIds": []}]}`，成功生成一笔待支付订单 |

店员、管理员调用 `/api/agent/orders/confirm` 返回 403；订单金额由后端按数据库实时价格重新计算，不采用请求体里的价格。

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
- 扩展（v2.5）：AI 点单助手，支持 OpenAI Chat Completions 兼容平台、工具调用、三角色权限（顾客生成草稿并手动确认下单，店员 / 管理员只读查询）；
- 修复（v2.5.1）：并发支付取餐号不重复（支付串行并按当日最大取餐号加一）、跨标签页账号切换检测、只有顾客发起取消申请后店员才能确认取消、改价或下架后提交前要求核对或移出购物车；补充金额/字段长度/备注/页码/日期校验与友好提示，以及移动端、刷新和 AI 快捷提问等体验修复；
- 修复（v2.5.2）：AI 助手回复支持 Markdown 排版（标题、加粗、列表和段落），回复内容先转义再渲染；
- 更新（v2.5.3）：AI 助手支持授权推荐并补齐规格、换杯替换旧草稿、草稿加入购物车或新开一单，补充 900px 分屏管理表格和手机端适配；
- 更新（v2.5.4）：AI 点单助手场景修复——只询价不生成草稿，未授权缺项继续追问，预算限制和不存在规格不被擅自替换，支持撤回未提交草稿，并限制超量、越权和提示词注入类请求；
- 未完成：支付记录及管理端按日期查询、部署上线、每日库存、优惠券、销售看板、图片上传、一键叫号。
- 已知限制：AI 助手需要模型支持工具调用，当前为非流式一次性返回；模型偶尔只返回文字报价而没有生成草稿或答非所问属于已知情况，可重新提问或改用普通点单。



本项目有使用AI辅助 前端为AI辅助生成；SQL语句 mapper部分在ai辅助下生成；部分bug 代码检查也使用了AI辅助
支付功能当前为模拟支付，不接入真实第三方支付接口。
