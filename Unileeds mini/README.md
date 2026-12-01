# Unileeds mini

COMP2850 第 10 周本地学习与演示排练版。双击 **Start.cmd**，等待浏览器打开 http://127.0.0.1:8850/ 。服务启动后，四个小组功能可共用同一地址。双击 **Stop.cmd** 可关闭此文件夹启动的服务。

### 查看各板块

| 入口 | 可以试什么 | 数据来源 |
| --- | --- | --- |
| Overview | 根据利兹当前时间找下一堂尚未开始的课；查看最近的截止日期。页末可展开校园术语中文释义。 | 读取课表和浏览器内的截止日期；样例课表用完后显示空状态。 |
| Timetable | 选择 2026-12-02，看三节课的时间顺序和地点；选择 12-06，看无课状态。 | 小组 CSV；整合示例增加的楼名仅为了演练路线。校园地图链接打开学校地图。 |
| Exams | 搜索 COMP2850，查看样例考试的时段、Roger Stevens Building、教室和座位 A-14。 | 小组考试 CSV。 |
| Notifications | 按 Events 筛选，打开详情，将通知移入 History，再 Restore。 | 小组 TSV；真实活动保留主办方链接。样例预约仍是演示页面；已关闭的活动显示相应状态。历史保存在当前浏览器。 |
| Lost & found | 以 red 搜索名称或标签。上传一件测试物品，填写日期并可附照片，再查看详情、取消删除或确认删除。 | H2 数据库；首次启动建立六条小组示例，之后保留本机的增删和图片。 |
| Deadlines | 阅读英国及浏览器当地时区；添加带明确时区和 HTTPS 提交链接的个人条目，再刷新核对。 | 两条标明日期的 Gradescope 快照。个人条目保存在本浏览器本地。 |

### 来源与课程对应

四个模块取自 [小组仓库](https://github.com/RowenZhang/make_unileeds_great_again/tree/9bfc0a1f97018aa850fdbdbdd486a5e38554d2ad) 的同一版本。沿用组内课表与考试的 CSV 读取及筛选、通知的详情与历史逻辑、失物招领的持久化及校验。

- Daily Timetable · Zhengyunrui Zhang；Exam Time & Location · Guo Chen；Notifications · Jiaxi Huang；Lost & Found · Junchen Jiang。分工依据仓库 README。
- 本地整合改动包括单一 Ktor 入口、共享 Pebble 布局、首页、截止日期规划、手机排版、示例楼名和跨板块测试。小组的独立开发成果及此次整合可据此区分。
- 1.6 的移动端画像对应首页下一节课、清晰术语和校园地图。1.7 的验收场景对应下一节课筛选、空状态、截止日期排序及显式时区。1.9 正式提交物是本人录制并配音的个人视频。题单限定 AI 为辅导用途，本地整合示例供学习对照。
- 导航与版式参考 [Minerva Organisations](https://minerva.leeds.ac.uk/ultra/organization) 和 [University of Leeds](https://www.leeds.ac.uk/)。首页 Great Hall 照片来自[利兹大学官网](https://www.leeds.ac.uk/images/resized/450x300-0-0-1-80-Untitled_design__52__2.png)，已存于本地。DM Sans 与 Bootstrap Icons 的授权文本随资源附带。

### 运行与测试

需要 Java 17 或以上，启动器优先使用本机 IntelliJ 自带的 Java。运行包在 `app/campus-hub.jar`，从本目录也可执行 `java -jar app/campus-hub.jar`。课程原始数据保存在 `data`。可用 `PORT` 自选端口。`TIMETABLE_CSV`、`EXAM_CSV`、`NOTIFICATIONS_FILE` 和 `LOST_FOUND_DATA` 支持覆盖数据路径。

用 IntelliJ 打开 `pom.xml` 查看 Kotlin 代码。命令行可用 JDK 17+ 和 Maven 执行 `mvn package`，将 `target/campus-hub.jar` 复制到 `app` 后重启。用 Python 3 执行 `python -m unittest discover -s tests -v` 测试；如果默认 java 是旧版本，请将 `JAVA_EXE` 指向 Java 17+ 的 java.exe。测试使用独立临时目录。
