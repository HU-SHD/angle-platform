# Angle Platform

> 本地运行的「项目结构工具箱」：扫描目录、按 YAML 建空项目、格式转换、表格互转、项目备份、README → Prompt 助手。

![Angle Platform 图标](docs/icon.png)

Angle Platform 是一个用 Java + Swing 构建的 Windows 桌面平台，当前包含 6 个模块：

1. **目录扫描**：输入绝对目录，迭代读取目录树，预览并导出 UTF-8 TXT。
2. **YAML 建目录**：按 YAML 层级和父路径批量创建空目录、空文件，不覆盖已有内容。
3. **格式转换**：TXT、MD、YAML、YML、XML 之间的粗略转换。
4. **表格转换**：CSV、Excel、TXT 表格互转，支持多工作表。
5. **项目备份**：ZIP 压缩包或副本复制，自定义后缀/时间戳/排除规则，生成备份清单。
6. **Prompt 助手**：上传 README + 选择目录，自动生成用于大模型项目解读的结构化提示词。

所有操作都在本机完成，不上传文件、不依赖网络。发布包自带 Java 运行时，**目标电脑不需要安装 Java**。

---

## 界面预览

![目录扫描](docs/screenshot-scan.png)

更多截图：

- [YAML 建目录](docs/screenshot-yaml.png)
- [格式转换](docs/screenshot-convert.png)
- [表格转换](docs/screenshot-table.png)
- [项目备份](docs/screenshot-backup.png)
- [Prompt 助手](docs/screenshot-prompt.png)

---

## 快速开始

### 方式 A：便携版（推荐，无需 Java）

1. 解压 `AnglePlatform-1.1.0-portable.zip`（或直接使用 `dist/AnglePlatform/` 文件夹）。
2. 双击 **`AnglePlatform.exe`**。
3. 不要只复制 exe：`app/` 和 `runtime/` 必须与 exe 放在同一目录。

> 便携版没有做商业代码签名，Windows SmartScreen 首次运行时可能提示“未知发布者”；确认文件来源后可选择“更多信息 → 仍要运行”。

> 便携版是 `app-image`：一个文件夹，里面有 exe、应用 jar 和精简 Java 运行时。整个文件夹可以拷贝到 U 盘或另一台 Windows 10/11 x64 电脑直接运行。

也可以把文件作为参数传给 exe，程序会直接打开“格式转换”并载入文件：

```bat
AnglePlatform.exe D:\docs\notes.txt D:\config\application.yaml
```

### 方式 B：源码运行

环境要求：

- JDK 17 或更高版本（建议 JDK 21/23）
- Apache Maven 3.9+
- Windows 10/11（打包脚本使用 PowerShell 与 jpackage）

```bat
mvn clean package
java -jar target\angle-platform.jar
```

或者双击 `run-dev.bat`。

### 方式 C：自己打包便携版

```powershell
.\build-portable.ps1
```

脚本会执行测试、打 fat jar、用 `jpackage` 生成 app-image，并压缩为：

```text
dist/AnglePlatform/AnglePlatform.exe
dist/AnglePlatform-1.1.0-portable.zip
```

如需 Windows EXE 安装包（需要本机安装 WiX Toolset 3.x）：

```powershell
.\build-portable.ps1 -Installer
```

---

## 功能说明

### 1. 目录扫描

- 必须输入**绝对目录**，例如 `D:\work\my-project`。
- 使用显式栈迭代读取，不用递归，避免深目录栈溢出。
- 默认包含隐藏项；可排除常见构建缓存（`.git`、`node_modules`、`target`、`build`、`dist` 等）。
- 支持排除通配符：`.git, node_modules, *.log, **/tmp`。
- 可设置最大深度（0 表示不限）。
- 符号链接 / 目录联接只展示、不跟随，避免循环。
- 预览树默认展开前两层；超大树只渲染前 20,000 个节点，完整内容仍可导出 TXT。
- TXT 包含源目录、生成时间、目录/文件/链接/异常统计、大小、选项、排除规则、完整树和扫描警告。

默认输出路径为源目录旁边的 `<目录名>-structure.txt`。

### 2. YAML 建目录

只创建**空目录和空文件**，不写入内容，不覆盖已有同名项。

#### 写法一：嵌套目录树

```yaml
demo-project:
  README.md:
  .gitignore:
  pom.xml:
  src:
    main:
      java:
        com/example/App.java:
      resources:
        application.yml:
    test:
      java:
  docs:
    architecture.md:
  scripts:
    start.sh:
```

规则：

| YAML 写法 | 结果 |
| --- | --- |
| 值是一个对象（缩进子项） | 创建目录 |
| 值是字符串 / 数字 / 布尔值 | 创建空文件，值本身被忽略 |
| 值为空（`key:`） | 按名称推断：`pom.xml` → 文件，`src` → 目录 |
| 名称以 `/` 结尾 | 强制视为目录 |
| 路径里含 `/` | 自动补齐父目录 |
| 顶层只有一个项目名节点 | 该节点作为根目录 |
| 使用 `root:` / `name:` | 作为根目录名（界面里的“根目录名”优先级最高） |

#### 写法二：显式目录 / 文件清单

```yaml
name: hello-service
root: hello-service

directories:
  - src/main/java/com/example
  - src/main/resources
  - src/test/java

files:
  - pom.xml
  - README.md
  - .gitignore
  - src/main/resources/application.yml
```

`directories` / `dirs` / `folders` 中的条目一律作为目录；`files` 中的条目一律作为文件。文件路径的父目录会自动补齐。

示例：[samples/project-tree.yaml](samples/project-tree.yaml)、[samples/directories-and-files.yaml](samples/directories-and-files.yaml)。

安全与边界：

- 拒绝绝对路径、盘符、`..`、空段、Windows 非法字符和保留名称。
- 创建前显示根目录、目录数、文件数并二次确认。
- 同名文件/目录自动跳过；只创建不覆盖。
- 同一路径大小写冲突会直接报错（Windows 不区分大小写）。
- YAML 解析使用 SnakeYAML `SafeConstructor`，禁用任意对象构造。
- 单次最多 20,000 个条目。

### 3. 格式转换

支持输入 `.txt`、`.text`、`.md`、`.markdown`、`.yaml`、`.yml`、`.xml`；输出可选 TXT / MD / YAML (.yaml) / YAML (.yml) / XML。支持多选和拖放，转换结果会预览，失败会逐条显示。

| 源 → 目标 | 粗略转换行为 |
| --- | --- |
| TXT → MD | 添加文件名标题，正文保留 |
| MD → TXT | 去掉常见 Markdown 标记（标题、粗体、链接、代码围栏等） |
| TXT / MD → YAML | 生成 `source`、`source_format`、`content` 字面量块 |
| TXT / MD → XML | 包成 `<document><content><![CDATA[...]]></content></document>` |
| YAML → TXT | 输出带缩进的 `key: value` 结构视图 |
| YAML → MD | 标题 + `yaml` 代码块 |
| YAML → XML | 映射为 XML 元素；列表变成重复元素；`@attr` 变成属性 |
| XML → TXT | 输出元素层级、属性和文本的结构视图 |
| XML → YAML | 元素变 YAML 映射；属性加 `@` 前缀；重复子元素变列表 |
| XML → MD | 标题 + `xml` 代码块 |
| YAML/YML → YAML/YML | 规范化重新输出 |
| XML → XML | 安全解析后格式化输出 |

补充说明：

- 输出统一 UTF-8；输入优先 UTF-8，失败时回退 GB18030（适合 Windows 上常见的中文 TXT）。
- 默认不覆盖同名输出，自动生成 `-2`、`-3` 等后缀；勾选“覆盖同名输出”才会替换。
- 这是“粗略转换”，不追求格式无损往返；YAML 注释/锚点样式、XML 注释和混合内容顺序可能丢失。
- XML 解析禁用 DOCTYPE 和外部实体，避免 XXE。
- 单个文件上限 20 MB。
- 目标扩展名 `.yaml` 或 `.yml` 可在界面选择。

### 4. 表格转换（CSV / Excel / TXT）

- 输入：`.csv`、`.xlsx`、`.xls`、`.txt`、`.tsv`。
- 输出：`.csv`、`.xlsx`、`.txt`。
- CSV 默认逗号，TXT 默认制表符；读取时会自动识别逗号、制表符、分号和竖线。
- 支持 RFC 4180 风格引号、转义引号（`""`）、字段内换行、中文和 BOM。
- Excel 使用 Apache POI 读取 `.xlsx` / `.xls`，**支持多个工作表**：
  - Excel → Excel：保留全部工作表。
  - Excel → CSV / TXT：每个工作表输出一个文件，文件名带工作表名；只有一个工作表时不加后缀。
  - CSV / TXT → Excel：生成一个工作簿。
- Excel 数字、日期、布尔值、公式缓存结果会转成可读文本；日期输出为 `yyyy-MM-dd` 或 `yyyy-MM-dd HH:mm:ss`。
- Excel 输出带表头样式、冻结首行和自动筛选。
- CSV 输出带 UTF-8 BOM，方便 Excel 直接打开中文；TXT 输出为制表符分隔文本。
- 单文件上限 50 MB、10 万行；默认不覆盖同名输出。

示例：[samples/sample-table.csv](samples/sample-table.csv)、[samples/sample-table.txt](samples/sample-table.txt)。

### 5. 项目备份（简易快照）

把整个项目目录保存为 ZIP 压缩包或完整副本。不是 Git 仓库，不执行提交/分支；每次生成一个独立快照。

配置项：

| 配置 | 说明 |
| --- | --- |
| 源项目 | 要备份的绝对目录 |
| 备份到 | 输出目录，可不存在，程序会创建 |
| 备份后缀 | 默认 `-backup`；支持 `${date}`、`${time}`、`${datetime}` 占位符 |
| 自动追加时间戳 | 默认开启；如果后缀中已有日期/时间占位符则不重复追加 |
| 备份方式 | `ZIP 压缩包` 或 `副本复制` |
| 排除规则 | 逗号分隔，支持 `*`、`?`、`**/目录`；默认排除 `.git`、`target`、`node_modules` 等 |
| 包含隐藏文件 | 默认开启（`.gitignore` 等仍会备份） |

生成规则：

- ZIP：`目标目录/<项目名><后缀>.zip`，内部以备份名为根目录，包含空目录、文件清单 `.angle-backup-manifest.txt`。
- 副本：`目标目录/<项目名><后缀>/`，目录结构与源项目一致，并写入同样的清单。
- 同名输出自动加 `-2`、`-3` 后缀；不会覆盖。
- 备份前显示文件数、目录数、原始大小、输出路径和磁盘空间警告。
- 符号链接只跳过、不跟随；源项目不会被修改。
- 目标目录不能位于源项目内部，避免备份把自己装进去。
- 清单记录源路径、时间、方式、数量、大小和排除规则，方便区分多个快照。

### 6. Prompt 助手（README + 目录 → 大模型提示词）

- 上传 README（`.md` / `.markdown` / `.txt` / `.rst`），选择该项目根目录。
- 自动扫描目录树，并识别常见技术标记（Maven/Gradle、Spring Boot、MyBatis、MySQL、Node.js、React/Vue、Python、Go、Docker、GitHub Actions 等）。
- 生成包含以下内容的结构化 Prompt：
  - 角色设定和任务类型；
  - 项目根目录、README、目录统计；
  - README 摘录；
  - 目录树；
  - 输出表格要求；
  - “不要编造类名/版本，无法确认写需查看源码确认”等事实约束；
  - 你的补充要求。
- 风格可选：**项目解读 / 架构梳理 / 新人上手 / 代码审查**。
- README 超过 12,000 字符、目录树超过 16,000 字符会自动截断，并在 Prompt 中标注。
- 生成后可复制到剪贴板，或保存为 `.md` / `.txt` 文件。
- 示例：[samples/demo-readme.md](samples/demo-readme.md)。

---

## 开箱即用的文件格式有哪些？

Java 桌面程序常见的交付形态对比如下：

| 形态 | 形态说明 | 目标机需要 Java？ | 优点 | 代价 |
| --- | --- | --- | --- | --- |
| **app-image 便携目录**（当前采用） | `AnglePlatform.exe` + `app/` + `runtime/` | 不需要 | 解压即用、免安装、可放 U 盘、最稳定 | 是一个文件夹，不是单个 exe |
| **jpackage EXE 安装包** | 一个 Setup.exe 安装器 | 不需要 | 用户双击安装、开始菜单/桌面快捷方式 | 构建需要 WiX Toolset；安装后写入系统 |
| **jpackage MSI** | Windows Installer 包 | 不需要 | 适合企业域部署、静默安装 | 构建需要 WiX；普通用户不如 exe 直观 |
| **可执行 uber-JAR** | 单个 `angle-platform.jar` | 需要 Java 17+ | 跨平台、开发调试方便 | 不是真正“开箱即用” |
| **Launch4j 包装 exe** | exe 壳 + 外部/内嵌 JRE | 视配置而定 | 可做单 exe 外观 | 仍需处理 JRE，构建链更绕 |
| **GraalVM native-image** | 单个原生 exe | 不需要 | 启动快、体积可控 | Swing/AWT 支持有限，构建复杂，反射需配置 |

本项目选择 **app-image 便携目录**：在“真正免安装 Java”和“构建稳定”之间最平衡。`build-portable.ps1 -Installer` 可在装有 WiX 3.x 的机器上额外生成 EXE 安装包。

---

## 项目结构

```text
angle-platform/
├─ pom.xml                       Maven 配置（FlatLaf + SnakeYAML + Apache POI）
├─ build-portable.ps1            jpackage 一键打包脚本
├─ run-dev.bat                   源码调试启动
├─ packaging/angle.ico           应用图标
├─ samples/                      YAML / TXT / MD / XML / CSV 示例
├─ docs/                         README 截图与图标
├─ src/main/java/com/angleplatform/
│  ├─ AnglePlatformApp.java      程序入口
│  ├─ core/                      扫描、YAML、格式转换、备份
│  ├─ core/table/                CSV / Excel / TXT 表格互转
│  ├─ core/prompt/               README + 目录生成 Prompt
│  ├─ ui/                        Swing 界面与主题
│  └─ util/                      路径、编码、大小格式化
└─ src/test/java/                31 个 JUnit 5 单元测试
```

构建产物：

```text
target/angle-platform.jar                     fat jar
dist/AnglePlatform/AnglePlatform.exe          便携版启动器
dist/AnglePlatform/runtime/                   自带 Java 运行时
dist/AnglePlatform-1.1.0-portable.zip         分发包
```

---

## 开发与测试

```bat
mvn test
mvn clean package
```

测试覆盖：

- 目录迭代扫描、隐藏项、排除规则、最大深度、TXT 树渲染
- YAML 嵌套树 / 显式清单 / 根目录覆盖 / 路径穿越拒绝 / 冲突拒绝 / 语法错误
- TXT/MD/YAML/XML 转换、YAML↔XML、XXE 拒绝、GB18030 回退、同名输出避让
- CSV / Excel / TXT 表格互转、引号与换行、多工作表拆分、中文与 BOM
- ZIP / 副本备份、排除规则、清单、时间戳后缀、目标越界拒绝
- README + 目录 Prompt 生成、技术标记识别、长文本截断

当前测试：`Tests run: 31, Failures: 0, Errors: 0`。

---

## 已知边界

- 仅面向 Windows 10/11 x64；界面字体优先使用微软雅黑。
- 目录扫描单次最多处理约 250,000 个条目，预览树最多渲染 20,000 个节点。
- 文本转换单文件上限 20 MB；表格转换单文件上限 50 MB、10 万行。
- Excel 只读取单元格值和公式缓存结果，不保留公式、图表、图片、批注、合并样式。
- YAML 采用安全构造器，不支持自定义对象标签。
- 转换是“粗略转换”，重要配置请保留原始文件。
- 备份不跟随符号链接；不是 Git，不提供历史回滚。
- 写文件默认不覆盖；批量 YAML 创建会逐项跳过已存在项。
- 界面使用 Swing，Linux/macOS 理论上可运行源码，但打包脚本只提供 Windows 版本。

---

## 上传到 GitHub

仓库已包含 `.gitignore` 和 GitHub Actions 工作流。`target/`、`dist/` 不进入仓库，发布包请放到 GitHub Releases。

```bat
cd /d D:\angle-platform
git init
git add .
git commit -m "feat: Angle Platform 1.1.0"
git branch -M main
git remote add origin https://github.com/<你的账号>/angle-platform.git
git push -u origin main
```

发布便携包：

```bat
gh release create v1.1.0 dist\AnglePlatform-1.1.0-portable.zip ^
  --title "Angle Platform 1.1.0" ^
  --notes "目录扫描、YAML 建目录、格式转换、表格转换、项目备份、Prompt 助手"
```

也可以在 GitHub 的 Actions 页面手动运行 `Build portable app`，下载构建产物。

---

## License

[MIT](LICENSE)

Copyright (c) 2026 Angle Platform contributors
