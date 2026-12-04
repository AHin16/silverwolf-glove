# 狼尊的手套 · 星铁键鼠适配

当前适配星铁安卓国服 `com.miHoYo.hkrpg` 4.7.0。安装 `silverwolf-glove` APK 后，可以从桌面打开「狼尊的手套」（`com.silverwolf.glove`），查看客户端版本、启动星铁或查看启用步骤。在 LSPosed 里启用新模块，作用域选择「崩坏：星穹铁道」。从旧星铁实验版迁移时，请停用旧模块，然后完全退出并重新启动星铁。

首页的「启用模块」开关默认开启，控制 PC（手柄）界面和键鼠适配。切换后请完全退出并重新启动星铁。关闭时跳过界面与输入改动，沿用游戏自身的设置。

## 使用

0.1.6 起，模块会在冷启动时强制选择手柄（控制器）模式，不再需要在设置里手动切换，也不需要连接手柄。启动后按 `Esc` 直接打开手机菜单（菜单界面）而不是地图，即可确认已处于手柄模式。

指针捕获跟随游戏自己的界面状态：

1. 启动、登录、点击「点击进入」都不受影响（此阶段不捕获指针，鼠标/触屏可正常点击）。
2. 进入可操控的大世界后立即自动捕获；转动鼠标即可控制镜头。
3. 按 `Esc`、`C`、`B`、`M`、`F1`–`F5` 等打开手机菜单、角色、背包、地图等界面时，指针自动释放，可以正常用鼠标点击界面；关闭界面回到大世界后自动重新捕获。
4. 用鼠标点击界面（而不是按键）关闭页面同样有效；手指触摸屏幕、手柄按键、切换到其他应用都会先释放指针。
5. 按住左 `Alt` 可临时释放光标，松开后恢复捕获。
6. 在背包等使用触摸转换的全屏界面，左键点击和拖动按触摸处理。角色页保留游戏原生的点击、拖动和滚轮操作，悬停时模型保持稳定。
7. 进入战斗后自动释放指针；战斗里鼠标点击按游戏原生处理（普攻/技能/选目标都正常），退出战斗回到大世界自动恢复捕获。
8. 地图：导航地图用鼠标拖动、滚轮缩放；「星轨航图」子界面鼠标拖动/点击可用，缩放请用两根手指在屏幕上捏合。

点击仍然使用捕获时的虚拟鼠标位置，因此长时间转动镜头后点击可能落在世界界面的按钮上（见「未解决」）。

## 实现

- 模块仅在星铁主进程中运行，启动时校验客户端版本。
- 星铁实验模块通过 Android Pointer Capture 获得相对位移，累加成可越过屏幕边缘的虚拟鼠标位置，再交给星铁现有的 `UnityPlayer.injectEvent(InputEvent)`。模块每 50 毫秒核对系统捕获状态。重新捕获时沿用 Unity 最后收到的位置，首个移动事件的位移归零，并过滤切换初期的过大位移。物理键盘仍交由游戏原生分发。
- 是否捕获由游戏自己的状态决定（与 0.9.2 的「界面状态」一节一致）：`UIManager` 的页面字段为 0 且 `CameraManager` 的主相机已就绪时才是「可操控的大世界」；任何全屏页面、登录/开屏阶段都不捕获。`Esc`/`C` 等打开界面的按键会立即释放，并保持 1.5 秒等待页面切换完成。


## 构建与诊断

使用 Python 3.11、Windows Android SDK、JDK 和原项目校验过的 `app/libs/api-82.jar`。本机的构建命令如下。

```powershell
python tools/build_star_rail.py --sdk E:/Android/sdk --jdk 'E:/Android/Android Studio/jbr'
```

产物为 `dist/silverwolf-glove-<版本>.apk`。`adb logcat -s silverwolf-glove:I` 可查看注入、界面状态校验、释放原因、Android 实际捕获状态以及被过滤的异常位移。`adb shell dumpsys input | grep "Pointer Capture:"` 可直接确认系统侧捕获状态（`UNCAPTURED` / `RELATIVE`）。

星铁 4.7.0 在 Android 17 平板上实际接收了虚拟坐标超出屏幕边缘的鼠标事件。0.1.2 的实机日志记录了多次 HUD 消失后释放、HUD 恢复判定后立即请求捕获及随后收到鼠标事件的完整过程。日志从 HUD 判定开始计时，未测量菜单动画耗时。

## 原生光标状态排查

在星铁国服 4.7.0 的 ARM64 `libunity.so` 中定位了光标显隐路径，用临时只读探针采样 Unity 的锁定模式、可见状态和 Android 光标图标的可见状态。用户每次启动后先在游戏设置中启用手柄模式。对照大世界与任务菜单截图，以及 `M`、`Esc` 的操作日志，三个字段在已观察到的界面之间始终为 `0 / 1 / 1`。窗口焦点和 Android Pointer Capture 的状态可单独观察。

这组 Unity 字段无法区分镜头操控和菜单。星铁对应的内部界面状态已在 0.9.2 定位（见下一节）。

## 0.9.2：按游戏内部界面状态捕获/释放（已实机验证）

### 结论

星铁把「当前打开的界面」记在托管对象 `UIManager` 里，`UIManager + 0x118` 是打包的页面状态：低 32 位 `0` = 大世界，`1` = 地图/背包/角色详情等全屏页面，`2` = 手机菜单；高 32 位在大世界为 `0x100`，打开全屏页面后为 `0x101`。`CameraManager + 0x168` 保存主相机句柄，开屏和登录/「点击进入」阶段为 `0`，真正进入大世界后变为非零（本机观察值 `0x7a70890000c390`）。

模块据此判断是否捕获：只有「页面状态为 0 且主相机已就绪」才请求 Android Pointer Capture；任何全屏页面、登录、开屏阶段都释放。由于登录界面本身也属于页面状态 0 且此时相机句柄状态不稳定，另外加了一条「进入大世界后第一次键盘/手柄输入才启用」的规则，避免启动时劫持鼠标导致无法点击「点击进入」。

### 定位过程

1. **枚举托管管理器**：`libil2cpp.so + 0x1b7b8548` 指向 `GlobalVars` 静态块对象，从对象起始地址每个 8 字节读取指针，用 il2cpp 对象布局验证（对象首 8 字节为 klass，klass + 0x58 为类名字符串指针），打印类名。得到 `UIManager`、`CameraManager`、`InputInterface`、`InControlActionsManager`、`InControlInputModule`、`GameCoreUISetting` 等管理器，分别在全局块 `+0x1558`、`+0x1400`、`+0x770`、`+0x1508`、`+0x1608`、`+0x1fa0`。
2. **状态差分**：在大世界、地图（`M`）、背包（`B`）、角色详情（`C`）、手机菜单（`Esc`）以及每次关闭后的返回大世界，逐个抓取这些管理器对象的前 0x600 字节并按字段对比。`UIManager + 0x118` 与状态一一对应；`UIManager + 0x70` 指向当前 `LuaUIController`（大世界恒为同一个对象，页面则不同），可作为辅助判据。
3. **排除登录误判**：分别在开屏、登录/「点击进入」、大世界抓取，`UIManager + 0x118` 在登录阶段同样为 0，无法区分登录与大世界；`CameraManager + 0x168` 在开屏/登录为 0、大世界非零，用它作为「大世界已就绪」的闸门。
4. **实机验证**：冷启动 → 登录阶段 `dumpsys input` 为 `UNCAPTURED`；点击进入大世界后按 `W` 首次输入 → `RELATIVE`；按 `C` 打开角色页 → `UNCAPTURED`；再按 `C` 返回 → `RELATIVE`；`Esc` 手机菜单同样释放/恢复。跨 7 个界面状态的字段采样全部一致。

### 限制

- 版本锁定：全局块地址、管理器槽位（`+0x1558`、`+0x1400`）和字段偏移（`+0x118`、`+0x168`）均针对国服 4.7.0 arm64。native 侧会校验 `UIManager`/`CameraManager` 类名和页面取值，校验失败时停用自动捕获（`world state unavailable`），不会盲读。
- 打开界面到页面状态更新之间有一个动画窗口；模块在按下 `Esc`/`C` 等界面的按键时立即释放，并保持 1.5 秒不重新捕获，避免在页面切换期间误捕获。
- 点击仍使用虚拟鼠标位置（见「未解决」）。

## 1.2.x：战斗原生鼠标与地图滚轮缩放

- 1.2.0：全屏页面之外（大世界、战斗、登录/加载）不再改写鼠标。战斗界面把鼠标事件原样交给游戏，点击普攻/技能按钮和点选敌人都按游戏自己的逻辑处理（此前把战斗点击改写成触摸，会变成只切换普攻/技能）。
- 1.2.5 起：导航地图（`SwitchAreaPage`）的滚轮缩放。星铁在控制器模式下不处理鼠标滚轮，地图的缩放控件是底部滑条两端的 −/＋ 按钮，所以模块把滚轮上下滚动翻译成对这两个按钮的触摸点按（坐标按屏幕尺寸比例 `x=0.475W`/`0.292W`, `y=0.92H`）。
- 1.3.x：同一地图页里的「星轨航图」（`WorldMapPage`）与导航地图输入能力不同——它只认触摸：鼠标点击/拖动都不生效。模块按页面控制器类名（`UIManager + 0x70` 对象的 `+0x10` 字符串）区分两个子界面：
  - `SwitchAreaPage`（导航地图）：整页原生鼠标，拖动/点击原样交给游戏，滚轮翻译成 −/＋ 点按；
  - `WorldMapPage`（星轨航图）：鼠标改写为触摸（拖动平移、点击正常），**缩放需要用手在屏幕上双指捏合**——模块不再把滚轮映射成捏合，因为合成捏合和游戏自身的捏合一样会误触星球图标（实测手指捏合也会误开星球，属于游戏原生行为），为避免误操作保留原生滚轮透传；
  - 角色界面 `AvatarMainPage`：原生鼠标（顶部角色选择栏可拖动、滚轮缩放、点击正常）。模型会跟随光标位置旋转（悬停也转，手指拖动顶栏同样会转），属于游戏原生行为，1.3.6 起接受、不再处理。
  - 其它页面（背包 `InventoryPage`、手机菜单 `MobilePhonePage`）：沿用 1.1.0 的触摸改写。

## 1.1.0：全屏页面与战斗的输入改写（已实机验证）

> 2026-11-28 补充（点击漂移实验结论）：星铁**不认 `AXIS_RELATIVE_X/Y` 相对轴**——把注入光标固定在屏幕中心、只用相对轴传移动时，视角完全无法旋转（1.1.2 实测）。视角严格等于光标位置的积分，因此"点击位置固定在中心"只能靠把光标位置瞬间挪到中心实现，而星铁会把它当成一次巨大的位置增量，导致点击/右键时镜头猛跳（1.1.1 实测）。1.1.3 曾尝试"每次捕获释放（开/关界面、战斗、切后台）时重置隐藏光标"来避免漂移跨界面累积，体验可用但用户选择保持 1.1.0。彻底解耦涉及星铁内部的视角和鼠标输入。

全屏界面里星铁会对鼠标位置做两件事，导致角色模型跟着鼠标转：移动鼠标时模型持续跟随，按下按键时模型转向点击位置。因此 1.1.0 起，页面内不再把鼠标事件交给游戏，而是按页面需要改写：

- 悬停/移动：全部吞掉（模型不转，系统光标照常移动）。
- 左键单击：改写成触摸 `ACTION_DOWN`/`ACTION_UP`（页面本来就是触屏界面，按钮、关闭、顶部头像点按都正常）。
- 左键拖拽：改写成触摸拖拽（地图平移、列表拖动可用）。
- 顶部约 10% 高度的角色选择栏：整段拖拽先扣住，只在松开位置补一次点按——拖动时模型不会转，拖到目标头像松开即可切换角色（实机用 adb 验证：从第一个头像拖到第五个松开，角色切换且模型保持正面）。实机对比确认：手指直接拖、关闭模块后的原生鼠标拖，在星铁里都只会转模型、不会滚动这排头像；因此这里"拖动不转模型 + 松开切换"是取舍，列表本身无法用拖动滚动。
- 右键：页面内直接忽略（避免误点）；滚轮：原样透传。
- 战斗：`GamePhaseManager + 0x10` 的当前阶段对象类名从 `AdventurePhase` 变为 `BattleGamePhase` 时自动释放捕获，战斗内的鼠标点击同样按触摸处理，技能按钮可点；战斗结束回到 `AdventurePhase` 后自动重新捕获（实机验证：进战斗后 `UNCAPTURED`，退出后自动 `RELATIVE`）。

注意：早期判断用的 `GamePhaseManager + 0x50` 整数并不是稳定的阶段编号（每个阶段实例创建时都会递增：大世界 5、战斗 13、战斗后回到大世界变成 18），所以最终改为判断阶段对象的**类名**。

### 未解决

- 长时间转动镜头后，虚拟鼠标位置会累积漂移，点击（普攻/冲刺）落在漂移后的屏幕上，可能命中世界界面按钮。星铁使用 InControl/Unity 原生输入，尚未定位可写入口。曾尝试「点击时把位置设到屏幕中心再复位」，但星铁按位置增量计算镜头，位置跳变会让镜头猛转，已回退。

## 触屏模式与手柄模式排查

- 星铁国服 4.7.0 启动时，Android 已枚举到 Xbox 手柄 `045e:02e0`，游戏仍显示触屏模式。用户在设置切到手柄模式后，游戏调用 `RPG.Client.RPGApplication:RestartApp()`，在同一个 Android 进程内重新进入开屏和登录流程。重载后，游戏读取了手柄的疾跑和交互键位设置。
- 游戏使用 InControl 1.8.8（build 9375）。断开 Xbox 后，`InControl.InputManager:UpdateInternal()` 刷新设备列表。游戏把 RAPOO 键盘和 EWEADN 鼠标列为未知手柄，当前设备匹配到 `AndroidTVRemoteUnityProfile`。此时玩家按 `Esc` 打开地图，触屏点手机图标无法打开手机菜单。重连 Xbox 后，游戏匹配 `XboxOneBluetoothAndroidUnityProfile`，同一进程里的 `Esc` 恢复打开手机菜单。
- 只读探针观察到了 Unity `PlayerPrefs` 中的手柄灵敏度、键位和底部提示配置。尚未找到能明确对应触屏与手柄模式的偏好键，也未定位模式枚举。探针对未知键只记录键名哈希和类型，可能漏掉同一个键的重复写入。设备识别状态会影响运行中的输入路由，还需要定位游戏自身的操控模式字段和当前界面的镜头输入状态。

### 冷启动默认模式

再次用已连接的 Xbox 手柄冷启动星铁，随后在同一进程切到手柄模式。记录所有 Unity `PlayerPrefs` 写入时，在确认切换到游戏开始重载之间没有观察到该文件写入。重载启动后才读到 `HotkeysSettings_Maze_FastRun_Gamepad` 和 `HotkeysSettings_Menu_MazeInteract_Gamepad`。本轮观察范围是 Unity `PlayerPrefs`，其他存储路径仍待验证。

原生栈确认切换会经过 `RPG.Client.RPGApplication:RestartApp()` 的通用重载路径。已复测的候选静态值中，有字段只在重载期间改变，回到登录页时已恢复。尚未定位能在首次初始化前选择手柄模式的字段或方法。用户观察到的键鼠与手柄提示可以在同一会话热切换，需要单独验证启动模式和当前提示设备两个状态。

## 0.1.6：冷启动直接进入手柄模式（已实机验证）

### 结论

星铁的输入/界面模式保存在 `libil2cpp.so` 里一个**普通静态 bool**（4.7.0 国服 arm64：字段 `0x1b7be150`，读访问器 `0xaed1254`，写访问器 `0xaed1290`）。它默认是 `0`（触屏模式），只有玩家在设置里切到手柄模式时才会被写成 `1`，随后游戏走 `RPG.Client.RPGApplication:RestartApp()` 在**同一进程内**重载，重载后的界面初始化读到 `1` 才构建手柄界面。冷启动时该字段从未被写过，因此无论手柄是否已连接、是否已枚举，游戏都会回到触屏模式。

0.1.6 在模块启动时把该字段写成 `1`：`Application.attach` 之后启动 native 线程，轮询 `libil2cpp.so` 加载完成，以 20 毫秒间隔写入 `1` 并持续 120 秒，覆盖开屏、登录和大世界初始化。字段写入前校验 getter/setter 头部 16 字节代码指纹，并由 getter 的 `adrp + ldrb` 指令推导字段地址，不盲写固定地址。

实机结果：冷启动后按 `Esc` 直接打开**手机菜单**（而不是地图），HUD 显示手柄按键提示（`状态效果 LT + RT`、`LS`、`A/X/Y`）；连接 Xbox 手柄与完全断开手柄两种情况均生效，只靠键鼠也能进入并使用手柄模式。日志会输出 `Controller mode startup hook armed`、`Controller mode flag at libil2cpp + 0x1b7be150`、`Controller mode applied`。

### 定位过程

1. **PC 端对照**：星铁 PC 版的切换实验表明，启动 UI 类型存在可写的静态字段。
2. **排除持久化**：完整快照 `shared_prefs/` 全部 XML，在"触屏启动 → 设置切手柄 → 重载 → 切回触屏"全过程里没有出现任何模式相关键；切换瞬间（`RestartApp` 前后）也没有该文件的写入。手柄相关的 `HotkeysSettings_*_Gamepad`、`OtherSettings_*ForController` 只是模式生效后的读取结果。
3. **内存差分**：研究探针在游戏进程内按需 dump `libil2cpp.so` 的 `.data/.bss`、`libunity.so` 的可写段和 `libil2cpp+0x1b7b8548` 指向的全局静态块，并进行"触屏快照 ×2（基线）→ 切手柄模式重载 → 快照 → 切回触屏重载 → 快照"的四份对比：只保留"两次触屏采样与切回触屏采样完全相同、手柄模式采样不同"的 4 字节单元，再筛 0～4096 的小整数，得到 `.data/.bss` 里 19 个候选、`libunity.so` 里 2 个候选，`0x1b7be150` 的 `0 → 1` 就在其中。
4. **静态反查**：在 `libil2cpp.so` 里扫描 `adrp` 到候选页并紧接 `add/ldr/ldrb/strb` 的引用，找到 `0xaed1254` 的 `ldrb w0,[x8,#0x150]` 读取与 `0xaed1290` 的 `ldrb … and w8,w19,#1 … strb w8,[x9,#0x150]` 写入，确认这是一个 C# 静态 bool 的访问器；下游 `0xab77730`、`0x9c17e0c` 等位置读取它后配置输入/灵敏度对象。
5. **运行时验证**：探针把该字节写成 `1` 后冷启动，游戏在启动早期即读取 `HotkeysSettings_Maze_FastRun_Gamepad`（触屏启动不会），`Esc` 行为变为打开手机菜单。

### 限制

- 版本锁定：字段与访问器地址、代码指纹均针对国服 4.7.0 arm64；游戏更新后 getter/setter 指纹不匹配时功能自动停用并打印警告，不会写内存。
- 强制窗口 120 秒：覆盖完整启动流程；启动后再切回触屏模式（设置内切换）不会被回写。若在启动 2 分钟内主动切触屏，可能出现字段被强制窗口回写的情况，等窗口结束即可正常切换。
- 只写这一个字节，不修改 APK、游戏资源或系统分区；`Esc`、指针捕获等其他功能沿用 0.1.5 的实现。

### 研究工件

本轮内存差分与反查使用的探针、dump 与脚本位于 `build/star-rail-prefs/`（已被 `.gitignore` 忽略，仅本机保留），包括 `diff.py`、`compare3.py`、`scan.py`、`scan_calls.py`、`native/memdump.cpp`。

### 已知限制：强制手柄模式后按键提示要动一下手柄才出现

强制手柄模式启动后，HUD 上的技能/秘技/切换角色等按键提示图标一开始不显示（只有右上角「状态效果 U」之类个别提示），必须让手柄真实产生一次输入（推摇杆或按任意手柄键）后，提示才会出现，之后键鼠与手柄可以正常热切换。已确认触发它的是"真实手柄输入"，以下方式均无效：

- `adb shell input gamepad/keyboard/mouse ...` 注入的真实 Android 输入事件；
- 模块内用 `UnityPlayer.injectEvent` / `dispatchGenericMotionEvent` / `dispatchKeyEvent` 注入手柄轴、手柄按键与键盘按键；
- 直接改 `libil2cpp` 里与提示相关的静态值（`0x1b7bb040` 的 0x100 标志）、`libunity` 里随提示切换的「-1/1/2」设备枚举（`0x2d033f0` 等 4 个槽位）。

注入的手柄事件确实会让 Unity/InControl 刷新设备列表（Unity 日志出现 `Change in attached Unity joysticks detected` 并匹配到 Xbox 手柄），但提示仍不出现，说明它依赖 InControl 的"当前活跃设备"而不是设备列表；该状态在托管内存里，尚未定位到可写字段或可调用入口。


临时可用办法：启动后按一下手柄任意键（或推一下摇杆）即可。

2026-11-28 后续尝试与结论：

- 用 root 在游戏进程内通过 `/dev/uinput` 创建临时虚拟手柄（`0.3.x` 实验版），确实能被 Android 识别为 `KEYBOARD | GAMEPAD | JOYSTICK` 设备并发出轴事件，但要么因 `UI_ABS_SETUP` 顺序错误无效，修正后仍未能让提示出现；同时这条路要求把 root 授权给「崩坏：星穹铁道」游戏进程，存在封号风险。
- 合成事件（Android 输入注入、Unity `injectEvent`、直接改静态字段）全部无效，提示依赖的是托管内存里的"活跃设备"状态，无 root 且不修改游戏代码的前提下没有找到可靠入口。
- 因此该问题暂时搁置，模块回到稳定版 `0.4.0`（只保留冷启动手柄模式，不包含任何 root 调用）。若以后继续，可考虑把 root 只授予模块应用（由游戏通过显式广播触发模块内的 root 服务），避免游戏进程接触 root；或继续逆向游戏的输入提示管理器。











## 方法 A（进行中）：改写游戏输入源

目标是找到星铁读取鼠标增量和按键的输入更新点，使相机独立于光标位置，消除大世界点击漂移与 HUD 误点。

已确认：

- 早期实验中，通过 `System.load(...)` 加载星铁模块原生库时，LSPosed 未调用 `native_init`。后续版本改用 `System.loadLibrary(...)`，已经验证回调可用。
- `libil2cpp` 唯一导出 `il2cpp_get_api_table`（RVA `0x6de42f0`）是 4 字节跳转进 `noelle` 加壳区；从非主线程调用会崩溃游戏进程。
- 星铁输入栈对象：`InControlInputModule`（全局块 `+0x1608`）含 `MouseState`(`+0x50`)、`TwoAxisInputControl`(`+0xc8`)、`BaseInput`(`+0x40`)、`EventSystem`(`+0x28`）；`InControlActionsManager`（`+0x1508`）含 `PlayerAdventureActions`(`+0x38`) 等。

下一步：在 native 库里写 `BRK #0` + SIGTRAP handler，在主线程第一次调用 `il2cpp_get_api_table` 时恢复原字节、调用取表并保存；随后按标准 Unity 2019 `il2cpp-api-functions.h` 顺序校验索引（先 `il2cpp_domain_get`/`il2cpp_domain_get_assemblies`），枚举 `UnityEngine.Input`，定位并 inline hook `GetAxis`/`GetMouseButton`（必要时 hook InControl 设备更新）。

### 方法 A 第一轮结论（2026-11-28，研究代理）

- `il2cpp_get_api_table`（libil2cpp RVA `0x6de42f0`）是**反篡改诱饵**：导出指令 `b 0x6dc82b8` 跳到磁盘加密页，运行时解密后实际是「把 x0 当数据指针写 1219 个 qword」的函数（`adrp x9,#0xf68000; add x9,#0x876; loop 0x4c3; str x10,[x0,#0x1480]`）。主线程以缓冲区调用可存活但返回随机值；无参调用会写坏栈/堆（此前 apitest 崩溃的真因）。**本构建不存在标准 il2cpp API 表**，进程内扫描 24 个候选全部指向游戏代码段，无 runtime `.text` 候选（`mem/api-scan3.txt`）。
- BRK/SIGTRAP 布防被 SELinux（untrusted_app）阻止：`/proc/self/mem`→EACCES；`process_vm_writev` 到 r-x 页→EFAULT；`mprotect(RW)`+写 BRK 可成功，但 `mprotect(RX)` 回加执行权限→EACCES(execmod)。一次实验导致游戏进程崩溃一次（仅进程内，无持久影响），之后改为安全失败、设备已恢复 1.4.1。
- `global-metadata.dat` 头部为 `MHY\0`，**metadata 也被加密**（`build/star-rail-mode/global-metadata.dat`）。
- 下一步路线（已明确）：① 让星铁模块拿到 LSPosed native hook：把 `libvovo_starrail_mode.so` 改为 `System.loadLibrary`/解压后 `loadLibrary` 加载，LSPosed 才会回调 `native_init` 并给 `hookFunction`（shadowhook 用匿名 execmem 绕 execmod）；② dump 进程内解密后的 metadata（可读映射，105MB 转储）解析 type/methodDefinitions，取 `UnityEngine.Input::GetAxis` 的 method index；③ 用它索引运行时已定位的 `libil2cpp+0x1a4f8130`（`methodPointers`，410,709 项）得到函数 RVA，用 `hookFunction` inline hook，实现「光标钉安全点 + 视角由注入增量驱动」。
- 研究输出：`build/star-rail-prefs/mem/approach-a-api-hook-findings.md`、`api-scan3.txt`、`api-hook2.txt`、`api-direct.txt`；脚手架 `build/star-rail-prefs/native/hook_probe.cpp`。


### 方法 A 第二轮结论（2026-11-28 晚）

**第 1 步完成：星铁模块已拿到 LSPosed native hook。**

- 模块 APK 增加 `assets/native_init`（列出 `libvovo_starrail_mode.so`），`ModeForce` 改为优先
  `System.loadLibrary("vovo_starrail_mode")`、失败再退回原来的两种 `System.load`；这样 LSPosed 会回调
  `native_init` 并下发 `hookFunction/unhookFunction`。
- 实机日志确认 `native_init version=2`、拿到 hook/unhook 指针；模块内用 shadowhook hook 自己的
  `probeTarget()` 自检，返回值由 2 变 20，证明 inline hook 在这台设备（untrusted_app + SELinux）可用，
  不依赖 `/proc/self/mem` 或 mprotect 回加执行权限。生产模块升到 1.4.3（versionCode 309）。
- 已知小问题：自检里 `unhookFunction` 返回非 0（`restored=-1`），即官方 unhook 调用失败；本方案一进程只 hook
  一次，不受影响，后续如需动态卸载再查。

**第 2 步受阻：加密 metadata 无法离线还原。**

- `global-metadata.dat`（105,609,844 B，外部存储 `files/il2cpp/Metadata/`）只有部分 stringLiteral 区域是明文
  （例如 `0x52a3e9f` 附近能读到 `Mouse X`、`Mouse Y`、`GridCollider`、`_Cells`），其余是 `MHY\0` 头 + 密文。
- 进程内该文件为 `r--s` 映射，但反作弊按页惰性解密/反转储：全内存（约 3.9 GB）扫描标准头 `0xFAB11BAF`
  0 命中；匿名大映射与 `libil2cpp` 常量数据段转储里也检测不到连续的 typeDefinitions/methodDefinitions 表
  （token 序列特征 0 命中）；把外部文件整份拉下来与静态副本逐页比较 0 页不同 → 解密页不落在 FUSE/page cache
  可见路径里。
- 活对象反查只成功到“类”这一层：il2cpp 全局块可用，`对象[0] -> klass+0x58` 能读出
  `UIManager/CameraManager/InputInterface/InControlInputModule/MouseState/PlayerAdventureActions/
  GamePhaseManager` 等类名；但该构建的 Il2CppClass/MethodInfo 是变体布局，按“方法表 = MethodInfo 指针数组”
  的启发式在类结构 0x0–0x500 内全部落空，全内存“code 指针 + 方法名字符串”扫描也没有命中目标方法名。
- 因此暂时拿不到 `UnityEngine.Input.GetAxis`/InControl 托管方法的 RVA；方法 A 现在卡在“找函数”，
  而不是“hook 能力”。`libil2cpp` 的 methodPointers 数组（410,709 项）本身已定位并转储，只缺 metadata
  的 method index 映射。

**备选注入实验均无效**：`input joystick motionevent --axis RX` 不转镜头；`input gamepad keyevent
BUTTON_A/R2` 无游戏动作（BUTTON_START 只触发系统聊天浮层）；未捕获指针时注入鼠标移动也不转镜头——
镜头旋转依赖指针捕获路径和游戏内鼠标位置增量，合成手柄事件替代不了。

**下一轮方向**：

1. 工程替代方案（不依赖 hook，优先验证）：利用“打开/关闭全屏页面时镜头基线会重置”的观察，在模块检测到
   进入页面/战斗、指针捕获释放后，注入一次“鼠标移到屏幕中心”的事件（forwarding 绕过吞事件逻辑），
   同时把模块虚拟坐标置中心；回到大世界后漂移归零。需要在页面/战斗切换时序上实机验证。
2. 继续原生 hook：破解本构建的 Il2CppClass/MethodInfo 变体布局（可对 `Il2CppCodeRegistration` 做针对性
   扫描，或分析 `libtprt.so` 的缺页解密）；拿到方法 RVA 后即可用已打通的 `hookFunction` 挂
   `GetAxis/GetAxisRaw` 或 InControl 设备更新。
3. 研究输出见 `build/star-rail-prefs/mem/approach-a-round2-findings.md`、`classdump3.txt`、
   `scan-mem.txt`、`search-refs.txt`、`il2cpp-data-*.bin`、`anon/*.bin`。

设备已恢复：安装 `dist/vovotool-star-rail-1.4.3.apk`（versionCode 309），重启游戏进入大世界，
`dumpsys input` 为 `Pointer Capture: RELATIVE`，模块工作正常；`release/star-rail/` 未改动。


### 1.4.4：页面切换时重置隐藏光标（方法 A 的过渡方案，已实机验证注入）

本轮先确认了星铁镜头输入的真实行为，再落地了一个不依赖 native hook 的漂移缓解方案。

**新确认的输入事实（研究探针 v311–v314）**

- `UnityPlayer.injectEvent` 注入**绝对鼠标坐标**（`ACTION_HOVER_MOVE`，`SOURCE_MOUSE`）可以驱动镜头，
  **不需要 Android 指针捕获**；而 `adb shell input mouse ...` 走系统分发路径不生效——此前用 adb
  做的“无捕获不转镜头”结论是路径假象，已修正。
- 相对输入在星铁里确实被忽略：`SOURCE_MOUSE_RELATIVE`（X/Y=增量）、`SOURCE_MOUSE` +
  `AXIS_RELATIVE_X/Y`（固定坐标）、以及捕获状态下直接 `dispatchCapturedPointerEvent` 投递相对事件，
  三种方式实测镜头都不转。镜头严格等于游戏内鼠标位置变化的积分。
- 从 il2cpp 内部调用注册表里找到了全部 PlayerLoop 输入系统的运行期函数指针
  （`ProcessMouseInWindow`/`UpdateInputManager`/`NewInputUpdate`/`SendMouseEvents`/`ResetInputAxis` 等，
  libunity 与 libil2cpp 都可 hook，RVA 见 `build/star-rail-prefs/mem/approach-a-round3-findings.md`），
  但用 `hookFunction` 挂上后计数为 0——这些“Proxy”入口不是游戏每帧实际调用的路径，游戏没有托管
  PlayerLoop 覆盖。原生 hook 路线仍需继续找真正的输入读取点。

**利用页面切换重置镜头基线**

实测：打开全屏页面时游戏会停用大世界镜头，页面内移动游戏内鼠标位置，关闭页面后世界镜头**不跳变**，
且游戏把“页面期间最后的位置”当作新的镜头基线。因此模块现在在 `world 0 → page >0` 的状态切换后
350ms（页面已稳定打开）注入一次“隐藏鼠标移到屏幕中心”的 `injectEvent`：

- 注入时设置 `forwarding` 标志，并让页面吞鼠标事件的分支优先放行模块自己的注入事件；
- 同时把模块虚拟坐标置为屏幕中心（`x/y = W/2, H/2`），回到大世界重新捕获后漂移从 0 开始；
- 日志：`Hidden pointer recentred for drift reset, injected=true`。

实机（1.4.4，versionCode 320）验证：进角色页触发释放捕获并注入中心成功，关页面后镜头无跳变，
捕获自动恢复；进程无崩溃。`docs` 之外的研究细节见
`build/star-rail-prefs/mem/approach-a-round3-findings.md`。

**边界与后续**

- 目前只在“进入全屏页面”时重置；战斗切换暂未注入（避免战斗镜头被注入事件影响），长按 Alt、
  切后台等其它释放场景也不重置。用户在一局内完全不打开页面时漂移仍会累积，HUD 点击拦截继续保留。
- 下一步仍是补齐方法 A：在 libunity 一侧定位真正的鼠标位置消费者（或改走 InControl 托管方法），
  把镜头改为相对增量驱动、点击固定中心，从而彻底不需要页面切换重置。


### 1.4.5 说明与第四轮研究小结

- 1.4.4 的“页面切换重置隐藏光标”保留；1.4.5（versionCode 325）内容与 1.4.4 相同，仅用于覆盖
  研究探针的版本号，设备上已安装并验证：大世界捕获 `RELATIVE`，进角色页/其它页面都会输出
  `Hidden pointer recentred for drift reset, injected=true`，返回大世界捕获自动恢复。
- 第四轮研究（探针 v321–v323，详细记录见 `build/star-rail-prefs/mem/approach-a-round4-findings.md`）：
  - 用“注入已知坐标 + 全内存扫描”定位到了鼠标位置的多个副本（Unity 坐标 `(x, H-y)` 与 Android
    坐标 `(x, y)` 并存）：`[anon]+0x2b860`、`[anon]+0x41f48/50`、`InControlInputModule+0x90/0x9c`
    （两个连续 Vector3）、以及若干 scudo 堆副本；
  - 把这些位置按 5ms 间隔连续重写 1.5 秒，**没有一个能让镜头旋转**（差分都是 0.0002 级）——
    它们都是派生缓存，镜头不直接读这些可写内存；
  - 因此“写鼠标坐标”这条捷径不可行；下一步要么做“同一帧内事件顺序”实验（MOVE→点击中心→MOVE
    回目标位置），验证点击是否走事件坐标；要么继续静态/动态分析真正的输入读取点（legacy Input
    的原生函数不在 il2cpp 内部调用注册表里，PlayerLoop Proxy 也不在每帧路径上）。


### 第五轮小结：事件时序无法解耦点击与镜头（1.4.6 = 1.4.4 内容）

- 探针 v330 增加 `mdown/mup/burst`，验证了 injectEvent 的鼠标点击对 HUD 有效（注入点击成功打开了
  商城页面，截图 `build/star-rail-prefs/mem/rt/e1-hud-click.png`）。
- 关键实验：把鼠标稳定在世界位置 (2345,678)，同一批注入
  `MOVE(2082,71) → DOWN(2082,71) → UP(2082,71) → MOVE(2345,678)`。
  结果商城**未打开**、镜头有轻微净变化——说明点击与镜头都使用同一份“帧末鼠标位置”，
  无法用事件顺序实现“点击固定 HUD/中心、镜头按增量”。
- 至此三条捷径（相对轴、写内存副本、事件时序）都已排除，方法 A 只剩“接管真正输入读取点”一条路；
  1.4.4 起的页面切换重置继续作为过渡方案。详细记录见
  `build/star-rail-prefs/mem/approach-a-round5-findings.md`。
- 设备已恢复：`dist/vovotool-star-rail-1.4.6.apk`（versionCode 331，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。


### 第六轮小结：Proxy 表与“delta 来源”否证（1.4.7 = 1.4.4 内容）

- 解码了 PlayerLoop Proxy 的运行时 dispatch 表：表项解出的目标全部落在 Proxy 自身代码区的跳板/续延，
  不是真正的输入系统函数；静态初值为 0、运行时构造。代码里对 PlayerLoop 系统名字符串的引用
  （0x16a84a8 等）反汇编后确认是在注册“托管 PlayerLoop API 的代理对象”，不是原生每帧系统表。
- 扩展鼠标位置扫描（int32、带 padding 的 float）仍只找到原来的浮点副本；
- **关键否证**：对 11 个候选字段先写入 x=2945（持续 1.5s）再注入一次鼠标事件，镜头全部不转
  （差分 0.0002–0.0014）——说明镜头直接消费 Unity 输入流的鼠标位移，不经过任何可写坐标缓存，
  “写内存”和“事件拼接”两条捷径都不可行。
- 后续只剩定位并 hook Unity 原生输入事件处理/消费者一条路（从 PlayerLoop 原生系统表或
  UnityPlayer JNI 输入入口顺调用链找），已记录在
  `build/star-rail-prefs/mem/approach-a-round6-findings.md`。
- 设备已恢复：`dist/vovotool-star-rail-1.4.7.apk`（versionCode 334，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。


### 第七轮小结：原生 PlayerLoop 表与 libunity JNI 表（1.4.8 = 1.4.4 内容）

- 用探针扫描 PlayerLoop 输入系统名字符串的引用（70 个名字 / 180 处引用），带代码指针的结构逐个检查后
  确认都是**托管代理对象/元数据记录**（名字 + 托管堆指针 + runtime 指针），不是原生 PlayerLoop 系统表；
  原生系统表没有暴露这些名字。
- 在 libunity 的 `.rela.dyn` 里定位到 JNI 方法表：签名 `(Landroid/view/InputEvent;)Z` 同组函数指针候选
  `libunity+0x245a704`；但表里相当多 JNI 名称/签名是**静态密文**（MHY 加密、运行时解密后注册），
  反汇编候选函数也更像 Java 对象处理而非事件注入核心。
- 下一步：运行期 hook `JNIEnv` 函数表里的 `RegisterNatives`，捕获 UnityPlayer 的明文 JNI 注册表，
  拿到 `injectEvent` 的 native 实现并顺调用链找 Unity 原生输入处理/鼠标状态。
- 设备已恢复：`dist/vovotool-star-rail-1.4.8.apk`（versionCode 336，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。
- 详细记录：`build/star-rail-prefs/mem/approach-a-round7-findings.md`。


### 第八轮小结：RegisterNatives 捕获成功，发现 MHY 保护层 agent 段（1.4.9 = 1.4.4 内容）

- **RegisterNatives 捕获**：在 libunity 加载前 hook `JNIEnv->RegisterNatives`，拿到 UnityPlayer 明文 JNI 表：
  `nativeInjectEvent` = `libunity+0x245a704`（另有 nativeSetInputArea/String、nativeSoftInput* 等）。
- 从设备拉取到 `libtprt.so` / `libMHYComboCrypto.so` / `libmain.so`；libtprt 是 ELF hook 框架，
  导出 `g_tprt_pfn_array`（54 项，libtprt 代码）与 `g_tprt_ori_array`（21 项，指向 libil2cpp/libunity）。
- **重大发现**：libunity/libil2cpp 的 ELF 末尾都被追加了相同的 “agent 段”（可执行 ~0x3550 字节 + RW 段），
  段内明文符号暴露了保护逻辑：`stub_decrypt_elf`、`stub_read/write/mmap/fopen/fread/fwrite/recv/send`、
  `ELF_HOOK_LoadMetadataFile`、`ELF_HOOK_InitializeRuntimeMetadata`、`ELF_HOOK_MetadataCache_Register`、
  `ELF_HOOK_unity_fileaccessor_read` 等 —— MHY 在文件读取/metadata 加载路径上做 hook 与解密。
- 同时确认 **libil2cpp 的 `.text` 按区域加密**：静态反汇编 `0x6e3a4e8` 等函数是乱码，运行时才由 tprt 解密；
  引用 `global-metadata.dat` 的代码（0x6e4c020）则是明文。
- 下一步：运行时 dump agent 段 RW 区拿 hook 注册表（LoadMetadataFile 等真实地址）→ 尽早 hook
  metadata 加载 → dump 明文 metadata → 解析方法 RVA → 回到托管方法 hook 的方法 A 主线。
- 设备已恢复：`dist/vovotool-star-rail-1.4.9.apk`（versionCode 341，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。
- 详细记录：`build/star-rail-prefs/mem/approach-a-round8-findings.md`。


### 第九轮小结：metadata 是 MHY 自定义加密格式（1.4.10 = 1.4.4 内容）

- agent 段 RW 区转储：多为加密/混淆数据（库名清单 + 密文串），无明文 hook 注册表。
- 新能力：在 libunity 加载前 hook libc `open/openat/fopen`，抓到 metadata 打开栈：
  `libil2cpp+0x6e15904 → +0x6e3a568（函数入口 0x6e3a4e8）→ +0x6e4c02c（引用 "global-metadata.dat" 的初始化代码）
   → libunity+0x1cabc40/0x1cab738/0x2382e28 …`；metadata 文件在外部存储，可直接 adb 拉取。
  同时确认 libunity/libil2cpp 的 `.text` 也是按区域加密（0x1cab738、0x6e3a4e8 静态反汇编为乱码）。
- 用看门狗线程在 libil2cpp 加载后立即 hook `libil2cpp+0x6e3a4e8`，抓到：
  `global-metadata.dat → magic "MHY\0"+密文`、`startup-metadata.dat → 另一块 MHY 密文`
  —— 加载函数返回的是 **MHY 自定义加密格式**，不是 Unity 标准 metadata。
- 全内存扫描标准 metadata 魔数 `0xFAB11BAF`：**0 命中** → 解密后的标准 metadata 从不整块落地，
  tprt 在访问时按需翻译。`libMHYComboCrypto.so` 只是 ComboSDK 的 AES/RC4/Base64 工具，不是 metadata 解密器。
- 结论：metadata 解析路线不可行；下一步改走**运行时 il2cpp 结构**（class 名称在 +0x58 已确认）：
  遍历 class → methods → methodPointer 拿托管方法 RVA，回到 hook 托管方法接管输入的主线。
- 设备已恢复：`dist/vovotool-star-rail-1.4.10.apk`（versionCode 346，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。
- 详细记录：`build/star-rail-prefs/mem/approach-a-round9-findings.md`。


### 第十轮小结：il2cpp 运行时类结构扫描（1.4.11 = 1.4.4 内容）

- 探针新增 `classScan`（memchr 优化 + 哈希引用搜索 + 候选结构转储）与 `hookMethodAt`（按
  `il2cpp <rva>` / `abs <addr>` 挂方法并计数，用于验证托管方法 hook 可行性）。
- 扫描结果（world 内，169 个类名字符串 / 20 个引用候选）：UIManager、CameraManager、
  InControlInputModule、PlayerAdventureActions 等都能找到“运行时类结构”——
  类名字符串在 il2cpp 托管堆（0x5f8…），同一对象上同时出现 `+0x10` 和 `+0x58` 两个字符串引用，
  且 `+0xc0` 起是连续代码指针（形如方法表/vtable）。这与第二轮“对象 [0]=klass、
  klass+0x58=name”的结论吻合。
- 下一步：用**托管对象实例**交叉验证类基址（`[obj]=klass`）→ 扫 `methods` 数组拿 MethodInfo 的
  name/methodPointer → 用 `hookMethodAt` 挂一个无参 Update 方法验证调用计数 → 再找
  InControl/相机类里“读鼠标位置”的方法。
- 设备已恢复：`dist/vovotool-star-rail-1.4.11.apk`（versionCode 350，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。
- 详细记录：`build/star-rail-prefs/mem/approach-a-round10-findings.md`。


### 第十一轮小结：il2cpp API 表尝试失败（代码运行时仍加密）（1.4.12 = 1.4.4 内容）

- 类/方法结构扫描进一步结果：`methodWalk` 的 methods 数组命中全是垃圾；`methodProbe` 从
  "Update"/"LateUpdate" 字符串反向找 MethodInfo（6582 个引用）**0 个**符合标准布局——
  运行时 MethodInfo 的 name 形态与标准 il2cpp 不一致（或布局有差异）。
- il2cpp API 表路线：libil2cpp 只导出 3 个 `il2cpp_*` 符号，其中 `il2cpp_get_api_table()` 可返回
  完整 Il2CppAPI 函数表。取得 Unity 2019.x 的 `il2cpp-api-functions.h` 并算出全部索引
  （domain/class/method/image 等）。但探针直接调用 `base+0x6de42f0` 时游戏 **SIGSEGV（fault 0x1b）**：
  该函数是 4 字节跳板 `b 0x6dc82b8`，而目标代码在运行时仍是**密文**（tprt 只对游戏自身的调用解密/
  重加密），外部直接调用执行到密文 → 崩溃。
- 结论：il2cpp API 直接调用不可行；类/方法结构也没有得到可信的 MethodInfo 数组。
  下一步：① 探针读取 `libil2cpp+0x6de42f0/0x6dc82b8` 运行时字节确认解密状态；
  ② 若仍是密文，改走捕获 tprt 解密输出（包装 `g_tprt_pfn_array` 的 54 个函数）dump 明文
  `.text`/metadata 页，再继续方法 A。
- 设备已恢复：`dist/vovotool-star-rail-1.4.12.apk`（versionCode 355，内容同 1.4.4），大世界、
  `Pointer Capture: RELATIVE`，页面切换重置正常；`release/star-rail/` 未动。
- 详细记录：`build/star-rail-prefs/mem/approach-a-round11-findings.md`。

### 1.4.16：重抓后避开 HUD 误点并保留普攻

- 捕获中的点击按完整手势处理。隐藏光标处于 HUD 区域或坐标刚切换、尚未确认时，拦下原鼠标点击。松开左键时点按大世界的普攻图标，鼠标位移仍可用于转镜头。
- 普攻图标按游戏视图的右下角定位。本轮在小米平板的横屏布局验证：按住左 Alt 时可点 HUD，光标停在 HUD 按钮上松开 Alt，随后直接左键可以普攻，镜头无跳变，原按钮未触发。其他 HUD 布局尚未实测。

### 1.4.17：重抓后保留右键冲刺

- 右键沿用捕获手势的 HUD 拦截。被拦下的右键在松开时点按大世界的冲刺图标，左键仍点按普攻图标。
- 小米平板横屏实测：光标停在 HUD 按钮上松开左 Alt，重新捕获后直接点右键可冲刺，原 HUD 按钮未触发。

### 1.4.18：退出菜单后沿用鼠标坐标

- 移除打开页面时延迟注入的回中事件。退出背包等页面重新捕获时，从 Unity 最后一次接受的鼠标坐标继续累计位移。捕获后遇到 HUD 区域的左键和右键仍使用普攻与冲刺分流。

### 1.4.19：过滤重抓时的绝对坐标

- 退出背包后、Android 确认重新捕获前，实机仍收到绝对鼠标事件，其位置与捕获保存的坐标差距很大。模块在大世界的捕获交接期间拦截这些事件，并丢弃位移为零的捕获移动。已在一加平板上用键盘进出背包、全程保持鼠标不动复测，镜头未再跳动。

### 1.4.20：左 Alt 点 HUD 时避免普攻

- 在大世界按住左 Alt 时，模块将完整左键点击转换为光标位置的一次触摸点按。如果先松左 Alt，则等左键完成后再恢复捕获。已在一加平板上确认 HUD 按钮正常打开，角色未触发普攻。

### 1.4.22：对话自动释放光标

- 实机采样中，对话开始后游戏仍处于 `AdventurePhase`，页面编号仍为 0，活动界面变为 `TalkDialog`。模块识别该界面后释放捕获。对话关闭后恢复大世界的自动捕获。

### 1.4.23：对话期间隔离鼠标与镜头

- 对话中拦截原始鼠标事件，将左键点击转换为光标位置的一次触摸点按，供对话推进和选项选择使用。

### 1.4.24：对话期间按住左键拖动镜头

- 左键移动超过系统拖动阈值后，模块转发触摸拖动。短按仍用于推进对话或选择选项，悬停保持镜头稳定。一加平板实测通过，关闭对话后恢复大世界指针捕获。

### 1.4.25：大世界自动捕获光标

- 进入可操控的大世界后直接捕获光标，去掉首次键盘或手柄按键要求和 `F8` 开关。登录页由游戏正常处理输入。
- 一加平板冷启动实测，登录页保持释放，仅用触屏点击「点击进入」后自动捕获。`F8` 不改变捕获状态，进出背包时正常释放和恢复。
